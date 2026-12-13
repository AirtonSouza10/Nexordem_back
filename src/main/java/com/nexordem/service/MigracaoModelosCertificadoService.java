package com.nexordem.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.nexordem.certificado.ContextoCertificado;
import com.nexordem.certificado.GeradorCertificado;
import com.nexordem.certificado.TemplateCertificado;
import com.nexordem.certificado.design.ConversorModeloFundo;
import com.nexordem.certificado.design.ValidadorDesign;
import com.nexordem.dto.MigracaoModeloCertificadoDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.CertificadoTemplate;
import com.nexordem.entidade.CertificadoTemplateVersao;
import com.nexordem.entidade.ModeloCertificado;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.CategoriaCertificado;
import com.nexordem.enumerator.TipoModeloCertificado;
import com.nexordem.mailing.enumerator.ModoEdicao;
import com.nexordem.repository.CertificadoTemplateRepository;
import com.nexordem.repository.CertificadoTemplateVersaoRepository;
import com.nexordem.repository.ModeloCertificadoRepository;
import com.nexordem.security.EscopoUnidadeService;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Converte os modelos antigos com imagem de fundo para o editor visual (uma vez, na subida, em segundo plano). O
 * modelo antigo continua existindo e os eventos seguem com ele ate alguem escolher a versao convertida. Para cada
 * conversao, o PDF antigo e o novo sao gerados com os dados de exemplo e comparados (similaridade no relatorio).
 * Modelos HTML seguem como "avancados".
 */
@Service
public class MigracaoModelosCertificadoService {

    private static final Logger log = LoggerFactory.getLogger(MigracaoModelosCertificadoService.class);
    private static final String ENTIDADE = "CertificadoTemplate";

    private final ModeloCertificadoRepository modelos;
    private final CertificadoTemplateRepository templates;
    private final CertificadoTemplateVersaoRepository versoes;
    private final GeradorCertificado gerador;
    private final ContextoCertificado contexto;
    private final TemplateCertificado template;
    private final EmissorDesignCertificado emissor;
    private final ArquivoService arquivos;
    private final AuditoriaService auditoria;
    private final ModeloCertificadoService acessoModelos;
    private final EscopoUnidadeService escopo;
    private final ObjectMapper json;
    private final TransactionTemplate tx;

    public MigracaoModelosCertificadoService(ModeloCertificadoRepository modelos,
            CertificadoTemplateRepository templates, CertificadoTemplateVersaoRepository versoes,
            GeradorCertificado gerador, ContextoCertificado contexto, TemplateCertificado template,
            EmissorDesignCertificado emissor, ArquivoService arquivos, AuditoriaService auditoria,
            ModeloCertificadoService acessoModelos, EscopoUnidadeService escopo, ObjectMapper json,
            PlatformTransactionManager transacoes) {
        this.modelos = modelos;
        this.templates = templates;
        this.versoes = versoes;
        this.gerador = gerador;
        this.contexto = contexto;
        this.template = template;
        this.emissor = emissor;
        this.arquivos = arquivos;
        this.auditoria = auditoria;
        this.acessoModelos = acessoModelos;
        this.escopo = escopo;
        this.json = json;
        this.tx = new TransactionTemplate(transacoes);
    }

    /** Na subida, em segundo plano (a comparacao abre o Chromium). */
    @EventListener(ApplicationReadyEvent.class)
    public void aoIniciar() {
        Thread.ofVirtual().name("migracao-modelos-certificado").start(this::converterPendentes);
    }

    /** Converte os modelos com imagem de fundo que ainda nao tem template (cada um na sua transacao). */
    public int converterPendentes() {
        List<Long> ids = tx.execute(s -> modelos.findAll().stream()
                .filter(m -> m.getTipo() == TipoModeloCertificado.IMAGEM_FUNDO && m.getImagemFundo() != null)
                .filter(m -> templates.findByModeloLegadoId(m.getId()).isEmpty()).map(ModeloCertificado::getId)
                .toList());
        int n = 0;
        for (Long id : ids == null ? List.<Long>of() : ids) {
            try {
                tx.executeWithoutResult(s -> converter(id));
                n++;
            } catch (RuntimeException e) {
                log.warn("Não foi possível converter o modelo de certificado {}: {}", id, e.getMessage());
            }
        }
        if (n > 0) {
            log.info("{} modelo(s) de certificado com imagem de fundo convertido(s) para o editor visual", n);
        }
        return n;
    }

    void converter(Long modeloId) {
        ModeloCertificado m = modelos.findById(modeloId).orElseThrow();
        Arquivo fundo = m.getImagemFundo();
        byte[] conteudoFundo = arquivos.conteudo(fundo);
        boolean pdf = "application/pdf".equals(fundo.getContentType());
        var resultado = ConversorModeloFundo.converter(m.getOrientacao(), fundo.getId(), pdf,
                pdf ? 0 : proporcao(conteudoFundo), gerador.lerCampos(m.getCamposPosicionados()),
                m.getVersoHtml() != null && !m.getVersoHtml().isBlank());
        ValidadorDesign.validar(resultado.design());
        List<String> avisos = new ArrayList<>(resultado.avisos());
        Long unidadeId = m.getUnidade() == null ? null : m.getUnidade().getId();
        Double similaridade = comparar(m, resultado.design(), unidadeId, avisos);
        Map<String, Object> relatorio = new LinkedHashMap<>();
        relatorio.put("similaridade", similaridade);
        relatorio.put("avisos", avisos);

        CertificadoTemplate t = new CertificadoTemplate();
        t.setEmpresaId(m.getEmpresaId());
        t.setUnidade(m.getUnidade());
        t.setNome(m.getNome().length() > 150 ? m.getNome().substring(0, 150) : m.getNome());
        String descricao = "Convertido do modelo com imagem de fundo \"" + m.getNome() + "\".";
        t.setDescricao(descricao.length() > 300 ? descricao.substring(0, 300) : descricao);
        t.setCategoria(CategoriaCertificado.PARTICIPACAO);
        t.setOrientacao(m.getOrientacao());
        t.setModoEdicao(ModoEdicao.LIVRE);
        t.setAtivo(m.isAtivo());
        t.setDesignJson(json.writeValueAsString(resultado.design()));
        t.setModeloLegadoId(m.getId());
        t.setMigracao(json.writeValueAsString(relatorio));
        templates.saveAndFlush(t);
        CertificadoTemplateVersao v = new CertificadoTemplateVersao();
        v.setTemplateId(t.getId());
        v.setVersao(1);
        v.setVersaoFormato(ValidadorDesign.VERSAO);
        v.setDesignJson(t.getDesignJson());
        versoes.save(v);
        Map<String, Object> depois = new LinkedHashMap<>();
        depois.put("nome", t.getNome());
        depois.put("convertidoDoModelo", m.getId());
        depois.put("similaridade", similaridade);
        auditoria.registrarComo(null, ENTIDADE, t.getId(), AcaoAuditoria.CRIACAO, null, depois);
    }

    /** PDF antigo × novo (primeira pagina, dados de exemplo): 1 = iguais. Nulo se o Chromium nao estiver disponivel. */
    private Double comparar(ModeloCertificado m, JsonNode design, Long unidadeId, List<String> avisos) {
        try {
            ContextoCertificado.Contexto ctx = contexto.ficticio(template, null, unidadeId);
            byte[] antigo = gerador.gerar(gerador.de(m), ctx, false);
            byte[] novo = emissor.pdf(design, ctx, unidadeId, null, false);
            double s = similaridade(antigo, novo);
            if (s < 0.9) {
                avisos.add("O PDF novo ficou diferente do antigo: confira no editor antes de usar nos eventos.");
            }
            return Math.round(s * 1000) / 1000.0;
        } catch (RuntimeException e) {
            log.warn("Comparação do modelo {} não foi feita: {}", m.getId(), e.getMessage());
            avisos.add("Não foi possível comparar com o PDF antigo: confira no editor.");
            return null;
        }
    }

    /** 1 - diferenca media de cinza da primeira pagina das duas folhas (36 dpi). */
    public static double similaridade(byte[] pdfA, byte[] pdfB) {
        try (PDDocument a = Loader.loadPDF(pdfA); PDDocument b = Loader.loadPDF(pdfB)) {
            BufferedImage ia = new PDFRenderer(a).renderImageWithDPI(0, 36, ImageType.GRAY);
            BufferedImage ib = new PDFRenderer(b).renderImageWithDPI(0, 36, ImageType.GRAY);
            int w = Math.min(ia.getWidth(), ib.getWidth());
            int h = Math.min(ia.getHeight(), ib.getHeight());
            long soma = 0;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    soma += Math.abs((ia.getRGB(x, y) & 0xFF) - (ib.getRGB(x, y) & 0xFF));
                }
            }
            return 1 - soma / (255.0 * w * h);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static double proporcao(byte[] imagem) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(imagem));
            return img == null ? 0 : (double) img.getWidth() / img.getHeight();
        } catch (IOException e) {
            return 0;
        }
    }

    /** Relatorio para a galeria: cada modelo antigo que o usuario ve e o que aconteceu com ele. */
    @Transactional(readOnly = true)
    public List<MigracaoModeloCertificadoDTO> relatorio() {
        acessoModelos.exigirEditorCertificados();
        List<ModeloCertificado> lista = modelos.listarVisiveis(escopo.exigirEmpresaId(), escopo.idsPermitidos());
        List<MigracaoModeloCertificadoDTO> r = new ArrayList<>();
        for (ModeloCertificado m : lista) {
            String unidade = m.getUnidade() == null ? null : m.getUnidade().getNome();
            if (m.getTipo() != TipoModeloCertificado.IMAGEM_FUNDO) {
                r.add(new MigracaoModeloCertificadoDTO(m.getId(), m.getNome(), m.getTipo(), unidade, m.isAtivo(),
                        "HTML", null, null, List.of()));
                continue;
            }
            var t = templates.findByModeloLegadoId(m.getId()).orElse(null);
            if (t == null) {
                r.add(new MigracaoModeloCertificadoDTO(m.getId(), m.getNome(), m.getTipo(), unidade, m.isAtivo(),
                        "PENDENTE", null, null, List.of()));
                continue;
            }
            Double sim = null;
            List<String> avisos = List.of();
            if (t.getMigracao() != null) {
                JsonNode rel = json.readTree(t.getMigracao());
                sim = rel.path("similaridade").isNumber() ? rel.path("similaridade").asDouble() : null;
                List<String> a = new ArrayList<>();
                rel.path("avisos").forEach(x -> a.add(x.asString()));
                avisos = a;
            }
            r.add(new MigracaoModeloCertificadoDTO(m.getId(), m.getNome(), m.getTipo(), unidade, m.isAtivo(),
                    "CONVERTIDO", t.getArquivadoEm() == null ? t.getId() : null, sim, avisos));
        }
        return r;
    }
}
