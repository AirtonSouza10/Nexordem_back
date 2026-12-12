package com.nexordem.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.certificado.ContextoCertificado;
import com.nexordem.certificado.TemplateCertificado;
import com.nexordem.certificado.design.ChromiumCertificados;
import com.nexordem.certificado.design.DadosDesign;
import com.nexordem.certificado.design.Molduras;
import com.nexordem.certificado.design.RenderDesignCertificado;
import com.nexordem.dto.DesignCertificadoRequestDTO;
import com.nexordem.email.ContextoEmail;
import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.FonteEnviada;
import com.nexordem.entidade.SessaoEvento;
import com.nexordem.enumerator.VarianteLogotipo;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.logotipo.LogotiposImpressao;
import com.nexordem.repository.FonteEnviadaRepository;
import com.nexordem.repository.SessaoEventoRepository;
import com.nexordem.security.EscopoUnidadeService;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Editor visual de certificados: designs de exemplo, previa resolvida (dados de exemplo ou de uma inscricao real),
 * PDF de teste no Chromium, arquivos que o editor desenha (logotipos, molduras, imagens, fontes) e paleta da
 * unidade.
 */
@Service
@RequiredArgsConstructor
public class DesignCertificadoService {

    public static final String NOME_LONGO = "Maria Aparecida dos Santos Vasconcelos de Albuquerque Cavalcanti Figueiredo";
    private static final DateTimeFormatter DATA_CURTA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Set<String> EXEMPLOS = Set.of("classico", "em-branco", "em-branco-retrato");
    /** Cores da identidade do sistema (navy, teal, dourado, grafite), sempre no fim da paleta. */
    private static final List<String> PALETA_SISTEMA = List.of("#0f1f3d", "#1f2a44", "#0d9488", "#14b8a6", "#b08d57",
            "#111827", "#6b7280", "#ffffff");

    private final RenderDesignCertificado render;
    private final ModeloCertificadoService modelos;
    private final CertificadoService certificados;
    private final ContextoCertificado contexto;
    private final TemplateCertificado template;
    private final ArquivoService arquivos;
    private final SessaoEventoRepository sessoes;
    private final FonteEnviadaRepository fontes;
    private final LogotiposImpressao logotipos;
    private final EscopoUnidadeService escopo;
    private final ObjectMapper json;

    public JsonNode exemplo(String nome) {
        modelos.exigirEditorCertificados();
        String arquivo = EXEMPLOS.contains(nome) ? nome : "classico";
        try (InputStream in = new ClassPathResource("certificados/exemplos/" + arquivo + ".json").getInputStream()) {
            return json.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Design com os dados trocados (o editor desenha exatamente isto); assinaturas e logotipos vao embutidos. */
    @Transactional(readOnly = true)
    public JsonNode previa(DesignCertificadoRequestDTO dto) {
        DadosDesign dados = dados(dto);
        ObjectNode d = render.resolver(dto.design(), dados);
        embutirImagens(d, dados);
        return d;
    }

    @Transactional(readOnly = true)
    public byte[] pdf(DesignCertificadoRequestDTO dto) {
        return render.pdf(dto.design(), dados(dto));
    }

    /** Miniatura da primeira pagina (JPEG, 640 px de largura) com os dados de exemplo da unidade. */
    @Transactional(readOnly = true)
    public byte[] miniatura(JsonNode design, Long unidadeId) {
        byte[] pdf = render.pdf(design, dados(new DesignCertificadoRequestDTO(design, null, unidadeId, null, null, false)));
        try (PDDocument d = Loader.loadPDF(pdf); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            float larguraPol = d.getPage(0).getMediaBox().getWidth() / 72f;
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 640f / larguraPol,
                    org.apache.pdfbox.rendering.ImageType.RGB);
            ImageIO.write(img, "jpg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Dados de exemplo (ou reais, com evento + inscricao) para o design. */
    @Transactional(readOnly = true)
    public DadosDesign dados(DesignCertificadoRequestDTO dto) {
        modelos.exigirEditorCertificados();
        Long unidadeId = dto.unidadeId();
        if (unidadeId != null) {
            escopo.verificarAcesso(unidadeId);
        }
        ContextoCertificado.Contexto ctx;
        List<String[]> programacao;
        if (dto.eventoId() != null && dto.inscricao() != null && !dto.inscricao().isBlank()) {
            ctx = certificados.contextoParaPrevia(dto.eventoId(), dto.inscricao());
            programacao = programacao(dto.eventoId());
        } else {
            ctx = contexto.ficticio(template, null, unidadeId);
            programacao = programacaoExemplo();
        }
        Map<String, String> v = new LinkedHashMap<>(ctx.valores());
        v.put("certificado.texto", ctx.textoPuro());
        if (dto.valores() != null) {
            dto.valores().forEach((k, val) -> {
                if (v.containsKey(k) && val != null && val.length() <= 300) {
                    v.put(k, val);
                }
            });
        }
        if (Boolean.TRUE.equals(dto.nomeLongo())) {
            v.put("participante.nome", NOME_LONGO);
        }
        List<DadosDesign.Assinatura> assinaturas = ctx.assinaturas().stream()
                .map(a -> new DadosDesign.Assinatura(a.nome(), a.cargo(),
                        a.imagem() == null ? null : new ChromiumCertificados.Recurso(tipoImagem(a.imagem()), a.imagem())))
                .toList();
        return new DadosDesign(v, assinaturas, ctx.logotipos(), programacao, fontesDa(unidadeId), arquivosComCache());
    }

    /** Arquivo de uma referencia do design para o editor (PDF vira PNG da primeira pagina). */
    @Transactional(readOnly = true)
    public ChromiumCertificados.Recurso recurso(String ref, Long unidadeId) {
        modelos.exigirEditorCertificados();
        if (unidadeId != null) {
            escopo.verificarAcesso(unidadeId);
        }
        DadosDesign dados = new DadosDesign(Map.of(), List.of(),
                ref.startsWith("logotipo:") ? logotipos.da(unidadeId) : null, List.of(), fontesDa(unidadeId),
                arquivosComCache());
        ChromiumCertificados.Recurso r = RenderDesignCertificado.recurso(ref, dados);
        if (r == null) {
            throw new RecursoNaoEncontradoException("Arquivo", ref);
        }
        return "application/pdf".equals(r.contentType()) ? primeiraPagina(r.conteudo()) : r;
    }

    /** Molduras de fabrica (chave e nome). */
    public List<Molduras.Moldura> molduras() {
        return Molduras.catalogo();
    }

    /** Paleta: cores tiradas do logotipo da unidade primeiro, depois as da identidade do sistema. */
    @Transactional(readOnly = true)
    public List<String> paleta(Long unidadeId) {
        modelos.exigirEditorCertificados();
        if (unidadeId != null) {
            escopo.verificarAcesso(unidadeId);
        }
        Set<String> cores = new LinkedHashSet<>();
        LogotiposImpressao.Imagem logo = logotipos.da(unidadeId).variante(VarianteLogotipo.PRINCIPAL);
        if (logo != null && logo.doCliente()) {
            cores.addAll(coresDominantes(logo.png(), 5));
        }
        cores.addAll(PALETA_SISTEMA);
        return List.copyOf(cores);
    }

    /** Cores mais frequentes da imagem (ignora transparente, quase branco e quase preto), em 4 bits por canal. */
    static List<String> coresDominantes(byte[] png, int quantas) {
        try {
            BufferedImage img = ImageIO.read(new java.io.ByteArrayInputStream(png));
            if (img == null) {
                return List.of();
            }
            Map<Integer, int[]> grupos = new java.util.HashMap<>();
            int passo = Math.max(1, Math.max(img.getWidth(), img.getHeight()) / 200);
            for (int y = 0; y < img.getHeight(); y += passo) {
                for (int x = 0; x < img.getWidth(); x += passo) {
                    int argb = img.getRGB(x, y);
                    if ((argb >>> 24) < 200) {
                        continue;
                    }
                    int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                    int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
                    if (max > 240 && min > 230 || max < 18) {
                        continue;
                    }
                    int chave = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
                    int[] acc = grupos.computeIfAbsent(chave, k -> new int[4]);
                    acc[0] += r;
                    acc[1] += g;
                    acc[2] += b;
                    acc[3]++;
                }
            }
            return grupos.values().stream().sorted((a, b) -> b[3] - a[3]).limit(quantas)
                    .map(a -> String.format("#%02x%02x%02x", a[0] / a[3], a[1] / a[3], a[2] / a[3])).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private java.util.function.Function<UUID, ChromiumCertificados.Recurso> arquivosComCache() {
        Map<UUID, ChromiumCertificados.Recurso> cache = new ConcurrentHashMap<>();
        return id -> cache.computeIfAbsent(id, i -> {
            Arquivo a = modelos.arquivoParaDesign(i);
            return new ChromiumCertificados.Recurso(a.getContentType(), arquivos.conteudo(a));
        });
    }

    /** Fontes enviadas pela unidade (o arquivo so e lido se o design usar). */
    public List<DadosDesign.Fonte> fontesDa(Long unidadeId) {
        if (unidadeId == null) {
            return List.of();
        }
        List<DadosDesign.Fonte> r = new ArrayList<>();
        for (FonteEnviada f : fontes.findByUnidadeIdAndAtivoTrueOrderByFamiliaAscPesoAscEstiloAsc(unidadeId)) {
            r.add(new DadosDesign.Fonte(f.getId(), f.getFamilia(), f.getPeso(), f.getEstilo(), () -> {
                Arquivo a = arquivos.buscar(f.getArquivoId());
                return new ChromiumCertificados.Recurso(a.getContentType(), arquivos.conteudo(a));
            }));
        }
        return r;
    }

    private List<String[]> programacao(Long eventoId) {
        List<String[]> linhas = new ArrayList<>();
        for (SessaoEvento s : sessoes.findByEventoIdOrderByOrdemAscInicioAscIdAsc(eventoId)) {
            linhas.add(new String[] { s.getInicio().format(DATA_CURTA), s.getTitulo(),
                    ContextoEmail.cargaHoraria(s.getCargaHoraria()) });
        }
        return linhas;
    }

    static List<String[]> programacaoExemplo() {
        return List.of(new String[] { "07/12/2026", "Abertura e painel: LGPD na advocacia", "4 horas" },
                new String[] { "08/12/2026", "Oficina: contratos eletrônicos", "4 horas" },
                new String[] { "09/12/2026", "Inteligência artificial e prática jurídica", "4 horas" });
    }

    /** Na previa do editor, assinaturas e logotipos vao como data URI (o navegador nao tem acesso ao evento). */
    private static void embutirImagens(ObjectNode d, DadosDesign dados) {
        for (JsonNode p : d.path("paginas")) {
            for (JsonNode e : p.path("elementos")) {
                ObjectNode props = (ObjectNode) e.path("props");
                if (props.path("imagem").asString("").startsWith("assinatura:")) {
                    props.put("imagem", dataUri(RenderDesignCertificado.recurso(props.path("imagem").asString(), dados)));
                }
                for (JsonNode it : props.path("itens")) {
                    if (it instanceof ObjectNode o && o.path("imagem").asString("").startsWith("assinatura:")) {
                        o.put("imagem", dataUri(RenderDesignCertificado.recurso(o.path("imagem").asString(), dados)));
                    }
                }
            }
        }
    }

    private static String dataUri(ChromiumCertificados.Recurso r) {
        return r == null ? null
                : "data:" + r.contentType() + ";base64," + Base64.getEncoder().encodeToString(r.conteudo());
    }

    static String tipoImagem(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 ? "image/jpeg" : "image/png";
    }

    private static ChromiumCertificados.Recurso primeiraPagina(byte[] pdf) {
        try (PDDocument d = Loader.loadPDF(pdf); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(new PDFRenderer(d).renderImageWithDPI(0, 110), "png", out);
            return new ChromiumCertificados.Recurso("image/png", out.toByteArray());
        } catch (IOException e) {
            throw new NegocioException("FUNDO_INVALIDO", "Não foi possível ler este PDF.");
        }
    }
}
