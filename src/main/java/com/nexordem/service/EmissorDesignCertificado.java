package com.nexordem.service;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import org.springframework.stereotype.Component;

import com.nexordem.certificado.ContextoCertificado;
import com.nexordem.certificado.design.ChromiumCertificados;
import com.nexordem.certificado.design.DadosDesign;
import com.nexordem.certificado.design.RenderDesignCertificado;
import com.nexordem.email.ContextoEmail;
import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.CertificadoTemplate;
import com.nexordem.entidade.CertificadoTemplateVersao;
import com.nexordem.entidade.FonteEnviada;
import com.nexordem.entidade.SessaoEvento;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.repository.CertificadoTemplateVersaoRepository;
import com.nexordem.repository.FonteEnviadaRepository;
import com.nexordem.repository.SessaoEventoRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Gera o PDF de um certificado com um template do editor visual (emissao, reemissao e previa do evento). Quem chama
 * ja conferiu a permissao. Arquivos (fundos, imagens, fontes enviadas) e designs das versoes sao imutaveis, entao
 * ficam em cache entre os certificados de um lote.
 */
@Component
public class EmissorDesignCertificado {

    /** PDF e a versao do template usada (fica no certificado). */
    public record Resultado(byte[] pdf, Long versaoId) {
    }

    private static final DateTimeFormatter DATA_CURTA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_ARQUIVOS = 48;
    private static final int MAX_DESIGNS = 32;

    private final RenderDesignCertificado render;
    private final CertificadoTemplateVersaoRepository versoes;
    private final ArquivoService arquivos;
    private final SessaoEventoRepository sessoes;
    private final FonteEnviadaRepository fontes;
    private final ObjectMapper json;
    private final Map<UUID, ChromiumCertificados.Recurso> cacheArquivos = lru(MAX_ARQUIVOS);
    private final Map<Long, JsonNode> cacheDesigns = lru(MAX_DESIGNS);

    public EmissorDesignCertificado(RenderDesignCertificado render, CertificadoTemplateVersaoRepository versoes,
            ArquivoService arquivos, SessaoEventoRepository sessoes, FonteEnviadaRepository fontes,
            ObjectMapper json) {
        this.render = render;
        this.versoes = versoes;
        this.arquivos = arquivos;
        this.sessoes = sessoes;
        this.fontes = fontes;
        this.json = json;
    }

    /** Certificado com a versao atual do template. */
    public Resultado gerar(CertificadoTemplate t, ContextoCertificado.Contexto ctx, Long eventoId,
            boolean incluirVerso) {
        CertificadoTemplateVersao v = versoes.findByTemplateIdAndVersao(t.getId(), t.getVersaoAtual())
                .orElseThrow(() -> new NegocioException("TEMPLATE_SEM_VERSAO",
                        "O modelo de certificado \"" + t.getNome() + "\" está sem a versão atual."));
        JsonNode design = cacheDesigns.computeIfAbsent(v.getId(), id -> json.readTree(v.getDesignJson()));
        Long unidadeId = t.getUnidade() == null ? null : t.getUnidade().getId();
        return new Resultado(pdf(design, ctx, unidadeId, eventoId, incluirVerso), v.getId());
    }

    /** PDF de um design (ex.: previa da configuracao ainda nao salva). Sem o verso quando o evento nao quer. */
    public byte[] pdf(JsonNode design, ContextoCertificado.Contexto ctx, Long unidadeId, Long eventoId,
            boolean incluirVerso) {
        JsonNode d = design;
        if (!incluirVerso && design.path("paginas").size() > 1) {
            ObjectNode copia = (ObjectNode) design.deepCopy();
            ArrayNode paginas = (ArrayNode) copia.path("paginas");
            while (paginas.size() > 1) {
                paginas.remove(paginas.size() - 1);
            }
            d = copia;
        }
        return render.pdf(d, dados(ctx, unidadeId, eventoId));
    }

    /** Valores, assinaturas, logotipos, programacao do evento e fontes da unidade para o render. */
    public DadosDesign dados(ContextoCertificado.Contexto ctx, Long unidadeId, Long eventoId) {
        Map<String, String> v = new LinkedHashMap<>(ctx.valores());
        v.put("certificado.texto", ctx.textoPuro());
        List<DadosDesign.Assinatura> assinaturas = ctx.assinaturas().stream()
                .map(a -> new DadosDesign.Assinatura(a.nome(), a.cargo(),
                        a.imagem() == null ? null : new ChromiumCertificados.Recurso(tipoImagem(a.imagem()), a.imagem())))
                .toList();
        return new DadosDesign(v, assinaturas, ctx.logotipos(), eventoId == null ? List.of() : programacao(eventoId),
                fontesDa(unidadeId), arquivosEmCache());
    }

    /** Linhas [data, atividade, carga] das sessoes do evento. */
    public List<String[]> programacao(Long eventoId) {
        List<String[]> linhas = new ArrayList<>();
        for (SessaoEvento s : sessoes.findByEventoIdOrderByOrdemAscInicioAscIdAsc(eventoId)) {
            linhas.add(new String[] { s.getInicio().format(DATA_CURTA), s.getTitulo(),
                    ContextoEmail.cargaHoraria(s.getCargaHoraria()) });
        }
        return linhas;
    }

    /** Fontes enviadas pela unidade (o arquivo so e lido se o design usar). */
    public List<DadosDesign.Fonte> fontesDa(Long unidadeId) {
        if (unidadeId == null) {
            return List.of();
        }
        List<DadosDesign.Fonte> r = new ArrayList<>();
        Function<UUID, ChromiumCertificados.Recurso> arquivo = arquivosEmCache();
        for (FonteEnviada f : fontes.findByUnidadeIdAndAtivoTrueOrderByFamiliaAscPesoAscEstiloAsc(unidadeId)) {
            r.add(new DadosDesign.Fonte(f.getId(), f.getFamilia(), f.getPeso(), f.getEstilo(),
                    () -> arquivo.apply(f.getArquivoId())));
        }
        return r;
    }

    /** Arquivos do sistema (imutaveis pelo id) com cache entre certificados. */
    public Function<UUID, ChromiumCertificados.Recurso> arquivosEmCache() {
        return id -> {
            ChromiumCertificados.Recurso r = cacheArquivos.get(id);
            if (r == null) {
                Arquivo a = arquivos.buscar(id);
                r = new ChromiumCertificados.Recurso(a.getContentType(), arquivos.conteudo(a));
                if (r.conteudo().length <= 8 * 1024 * 1024) {
                    cacheArquivos.put(id, r);
                }
            }
            return r;
        };
    }

    static String tipoImagem(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 ? "image/jpeg" : "image/png";
    }

    private static <K, V> Map<K, V> lru(int maximo) {
        return Collections.synchronizedMap(new LinkedHashMap<K, V>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> mais) {
                return size() > maximo;
            }
        });
    }
}
