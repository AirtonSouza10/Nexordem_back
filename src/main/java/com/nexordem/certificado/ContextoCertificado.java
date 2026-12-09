package com.nexordem.certificado;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.nexordem.email.ContextoEmail;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.SessaoEvento;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.FuncaoEquipe;
import com.nexordem.enumerator.TipoCertificado;
import com.nexordem.enumerator.TipoEvento;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.logotipo.LogotiposImpressao;
import com.nexordem.repository.ArquivoRepository;
import com.nexordem.repository.SessaoEventoRepository;
import com.nexordem.service.ArquivoService;
import com.nexordem.service.QrCodeService;
import com.nexordem.utils.CpfUtils;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Valores das variaveis de um certificado (reais ou de exemplo para a pre-visualizacao). */
@Component
@RequiredArgsConstructor
public class ContextoCertificado {

    public record Variavel(String nome, String descricao, String exemplo) {
    }

    /** Assinatura configurada no evento. arquivoId = imagem da assinatura (opcional). */
    public record Assinatura(String nome, String cargo, UUID arquivoId) {
    }

    /** Dados para preencher um certificado. */
    public record Dados(Evento evento, Pessoa pessoa, TipoCertificado tipo, String funcao, SessaoEvento sessao,
            int cargaHoraria, String codigo, LocalDateTime emitidoEm, String nomeImpresso) {
    }

    /**
     * @param valores variaveis simples (escapadas no HTML)
     * @param brutos blocos HTML gerados pelo sistema
     * @param textoPuro texto do certificado sem HTML (modelo com fundo)
     */
    public record Contexto(Map<String, String> valores, Map<String, String> brutos, String textoPuro,
            String urlValidacao, List<FundoCertificadoPdf.AssinaturaImagem> assinaturas,
            LogotiposImpressao.Conjunto logotipos) {
    }

    private static final Locale PT_BR = ContextoEmail.PT_BR;
    private static final DateTimeFormatter EXTENSO = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", PT_BR);
    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("d 'de' MMMM", PT_BR);
    private static final DateTimeFormatter DATA_CURTA = DateTimeFormatter.ofPattern("dd/MM/yyyy", PT_BR);

    public static final List<Variavel> VARIAVEIS = List.of(
            new Variavel("participante.nome", "Nome completo", "Maria Aparecida Souza"),
            new Variavel("participante.cpf", "CPF completo", "123.456.789-09"),
            new Variavel("participante.cpfMascarado", "CPF mascarado", "***.456.789-**"),
            new Variavel("participante.oab", "Número da OAB", "12345/DF"),
            new Variavel("evento.titulo", "Título do evento", "Seminário de Direito Digital"),
            new Variavel("evento.tipo", "Tipo (palestra, curso...)", "seminário"),
            new Variavel("evento.dataInicio", "Data de início por extenso", "7 de dezembro de 2026"),
            new Variavel("evento.dataFim", "Data de término por extenso", "9 de dezembro de 2026"),
            new Variavel("evento.periodo", "Período por extenso, com preposição", "de 7 a 9 de dezembro de 2026"),
            new Variavel("evento.local", "Local", "Auditório da Subseção"),
            new Variavel("evento.cargaHoraria", "Carga horária total do evento", "12 horas"),
            new Variavel("certificado.tipo", "Tipo do certificado", "Participante"),
            new Variavel("certificado.funcao", "Função (participante, palestrante, organizador(a)...)", "participante"),
            new Variavel("certificado.atividade", "Atividade/sessão em que atuou (equipe)", ""),
            new Variavel("certificado.cargaHoraria", "Carga horária certificada", "12 horas"),
            new Variavel("certificado.codigo", "Código de validação", "8F2K-91QX-7TZ3"),
            new Variavel("certificado.urlValidacao", "Link de validação", "https://exemplo/validar/8F2K-91QX-7TZ3"),
            new Variavel("certificado.dataEmissao", "Data de emissão por extenso", "10 de dezembro de 2026"),
            new Variavel("unidade.nome", "Nome da unidade", "Ceilândia"),
            new Variavel("unidade.descricao", "Unidade com o tipo (Subseção de...)", "Subseção de Ceilândia"),
            new Variavel("unidade.cidade", "Cidade da unidade", "Ceilândia"),
            new Variavel("comissao.nome", "Comissão organizadora", "Comissão de Direito Digital"),
            new Variavel("certificado.texto", "Texto do certificado (configurado no evento)", ""),
            new Variavel("certificado.qrcode", "QR code que abre a validação", ""),
            new Variavel("assinaturas", "Bloco com as assinaturas configuradas no evento", ""),
            new Variavel("evento.programacao", "Tabela da programação (para o verso)", ""),
            new Variavel("unidade.logo", "Logotipo da unidade (versão principal)", ""),
            new Variavel("unidade.logoFundoEscuro", "Logotipo da unidade para fundo escuro", ""),
            new Variavel("unidade.simbolo", "Símbolo da unidade", ""),
            new Variavel("unidade.logoMonocromatico", "Logotipo monocromático da unidade", ""),
            new Variavel("sistema.logo", "Logotipo do Nexordem", ""),
            new Variavel("evento.parceiros", "Logotipos dos parceiros e apoiadores", ""));

    /** Textos padrao: vao depois de "Certificamos que NOME". */
    public static final String TEXTO_PARTICIPANTE = "participou do evento “{{evento.titulo}}”, promovido pela"
            + " {{unidade.descricao}}{{#comissao.nome}} por meio da {{comissao.nome}}{{/comissao.nome}}, realizado"
            + " {{evento.periodo}}, com carga horária de {{certificado.cargaHoraria}}.";
    public static final String TEXTO_EQUIPE = "atuou como {{certificado.funcao}} no evento “{{evento.titulo}}”"
            + "{{#certificado.atividade}}, na atividade “{{certificado.atividade}}”{{/certificado.atividade}},"
            + " promovido pela {{unidade.descricao}}{{#comissao.nome}} por meio da {{comissao.nome}}{{/comissao.nome}},"
            + " realizado {{evento.periodo}}, com carga horária de {{certificado.cargaHoraria}}.";

    private final QrCodeService qrCode;
    private final SessaoEventoRepository sessoes;
    private final ArquivoRepository arquivos;
    private final ArquivoService arquivoService;
    private final ObjectMapper json;
    private final LogotiposImpressao logotipos;

    @Value("${api.front.url:http://localhost:4200}")
    private String frontUrl;

    public String urlValidacao(String codigo) {
        return frontUrl + "/validar/" + codigo;
    }

    /**
     * @param textoTemplate texto configurado no evento (com variaveis), renderizado escapado
     * @param assinaturasJson JSON da configuracao do evento (pode ser nulo)
     */
    public Contexto montar(Dados d, String textoTemplate, String assinaturasJson, TemplateCertificado template) {
        Map<String, String> v = new LinkedHashMap<>();
        Pessoa p = d.pessoa();
        Evento e = d.evento();
        v.put("participante.nome", d.nomeImpresso());
        v.put("participante.cpf", p.getCpf() == null ? "" : CpfUtils.formatar(p.getCpf()));
        v.put("participante.cpfMascarado", p.getCpf() == null ? "" : CpfUtils.mascarar(p.getCpf()));
        v.put("participante.oab", p.getOabNumero() == null ? "" : p.getOabNumero() + "/" + p.getOabUf());
        v.put("evento.titulo", e.getTitulo());
        v.put("evento.tipo", nomeTipo(e.getTipo()));
        v.put("evento.dataInicio", e.getDataInicio().format(EXTENSO));
        v.put("evento.dataFim", e.getDataFim().format(EXTENSO));
        v.put("evento.periodo", periodo(e.getDataInicio().toLocalDate(), e.getDataFim().toLocalDate()));
        v.put("evento.local", e.getLocal() == null ? "" : e.getLocal());
        v.put("evento.cargaHoraria", ContextoEmail.cargaHoraria(e.getCargaHorariaTotal()));
        v.put("certificado.tipo", nomeTipo(d.tipo()));
        v.put("certificado.funcao", d.funcao() == null ? "participante" : d.funcao());
        v.put("certificado.atividade", d.sessao() == null ? "" : d.sessao().getTitulo());
        v.put("certificado.cargaHoraria", ContextoEmail.cargaHoraria(d.cargaHoraria()));
        v.put("certificado.codigo", d.codigo());
        v.put("certificado.urlValidacao", urlValidacao(d.codigo()));
        v.put("certificado.dataEmissao", d.emitidoEm().format(EXTENSO));
        unidade(v, e.getUnidade());
        v.put("comissao.nome", e.getComissao() == null ? "" : e.getComissao().getNome());

        Map<String, String> brutos = new LinkedHashMap<>();
        brutos.put("certificado.texto", template.texto(textoTemplate, v));
        brutos.put("certificado.qrcode", qrcode(urlValidacao(d.codigo())));
        brutos.put("assinaturas", assinaturas(assinaturasJson));
        brutos.put("evento.programacao", programacao(e));
        LogotiposImpressao.Conjunto logos = logotipos.da(e.getUnidade().getId());
        brutos.putAll(logos.tagsHtml());
        return new Contexto(v, brutos, template.puro(textoTemplate, v), urlValidacao(d.codigo()),
                assinaturasComImagem(assinaturasJson), logos);
    }

    /**
     * Dados de exemplo para ver um modelo sem evento, com os logotipos reais da unidade (nula = os gerais do
     * cliente).
     */
    public Contexto ficticio(TemplateCertificado template, String textoTemplate, Long unidadeId) {
        Map<String, String> v = new LinkedHashMap<>();
        VARIAVEIS.forEach(x -> v.put(x.nome(), x.exemplo()));
        Map<String, String> brutos = new LinkedHashMap<>();
        brutos.put("certificado.texto", template.texto(textoTemplate == null ? TEXTO_PARTICIPANTE : textoTemplate, v));
        brutos.put("certificado.qrcode", qrcode(v.get("certificado.urlValidacao")));
        brutos.put("assinaturas", tabelaAssinaturas(List.of(
                new String[] { null, "Dra. Ana Lúcia Ribeiro", "Presidente da Subseção" },
                new String[] { null, "Dr. Carlos Eduardo Lima", "Presidente da Comissão" })));
        brutos.put("evento.programacao", """
                <table class="programacao"><thead><tr><th>Data</th><th>Atividade</th><th>Carga</th></tr></thead><tbody>
                <tr><td>07/12/2026</td><td>Abertura e painel: LGPD na advocacia</td><td>4 horas</td></tr>
                <tr><td>08/12/2026</td><td>Oficina: contratos eletrônicos</td><td>4 horas</td></tr>
                <tr><td>09/12/2026</td><td>Inteligência artificial e prática jurídica</td><td>4 horas</td></tr>
                </tbody></table>""");
        LogotiposImpressao.Conjunto logos = logotipos.da(unidadeId);
        brutos.putAll(logos.tagsHtml());
        String texto = textoTemplate == null ? TEXTO_PARTICIPANTE : textoTemplate;
        return new Contexto(v, brutos, template.puro(texto, v), v.get("certificado.urlValidacao"), List.of(
                new FundoCertificadoPdf.AssinaturaImagem("Dra. Ana Lúcia Ribeiro", "Presidente da Subseção", null),
                new FundoCertificadoPdf.AssinaturaImagem("Dr. Carlos Eduardo Lima", "Presidente da Comissão", null)),
                logos);
    }

    private static void unidade(Map<String, String> v, Unidade u) {
        v.put("unidade.nome", u.getNome());
        v.put("unidade.descricao", descricaoUnidade(u));
        v.put("unidade.cidade", u.getCidade() == null || u.getCidade().isBlank() ? "Brasília" : u.getCidade());
    }

    public static String descricaoUnidade(Unidade u) {
        String nome = u.getNome();
        if (u.getTipo() == TipoUnidade.SUBSECAO && !nome.toLowerCase(PT_BR).contains("subse")) {
            return "Subseção de " + nome;
        }
        return nome;
    }

    /** "em 7 de dezembro de 2026", "de 7 a 9 de dezembro de 2026", "de 28 de novembro a 2 de dezembro de 2026". */
    public static String periodo(LocalDate inicio, LocalDate fim) {
        if (fim == null || !fim.isAfter(inicio)) {
            return "em " + inicio.format(EXTENSO);
        }
        if (inicio.getYear() == fim.getYear() && inicio.getMonth() == fim.getMonth()) {
            return "de " + inicio.getDayOfMonth() + " a " + fim.format(EXTENSO);
        }
        if (inicio.getYear() == fim.getYear()) {
            return "de " + inicio.format(DIA_MES) + " a " + fim.format(EXTENSO);
        }
        return "de " + inicio.format(EXTENSO) + " a " + fim.format(EXTENSO);
    }

    public static String funcao(FuncaoEquipe f, String descricao) {
        return switch (f) {
            case ORGANIZADOR -> "organizador(a)";
            case COORDENADOR -> "coordenador(a)";
            case PALESTRANTE -> "palestrante";
            case MEDIADOR -> "mediador(a)";
            case DEBATEDOR -> "debatedor(a)";
            case MESTRE_CERIMONIAS -> "mestre de cerimônias";
            case APOIO -> "equipe de apoio";
            case CHECKIN -> "equipe de credenciamento";
            case OUTRO -> descricao == null || descricao.isBlank() ? "colaborador(a)" : descricao.trim();
        };
    }

    public static TipoCertificado tipo(FuncaoEquipe f) {
        return switch (f) {
            case PALESTRANTE -> TipoCertificado.PALESTRANTE;
            case ORGANIZADOR, COORDENADOR -> TipoCertificado.ORGANIZADOR;
            default -> TipoCertificado.OUTRO;
        };
    }

    public static String nomeTipo(TipoCertificado t) {
        return switch (t) {
            case PARTICIPANTE -> "Participante";
            case PALESTRANTE -> "Palestrante";
            case ORGANIZADOR -> "Organização";
            case OUTRO -> "Equipe";
        };
    }

    private static String nomeTipo(TipoEvento t) {
        return switch (t) {
            case PALESTRA -> "palestra";
            case CURSO -> "curso";
            case WORKSHOP -> "workshop";
            case SEMINARIO -> "seminário";
            case CONGRESSO -> "congresso";
            case OUTRO -> "evento";
        };
    }

    private String qrcode(String url) {
        return "<img class=\"qrcode\" src=\"data:image/png;base64,"
                + Base64.getEncoder().encodeToString(qrCode.png(url, 300)) + "\" alt=\"QR code de validação\"/>";
    }

    public List<Assinatura> lerAssinaturas(String assinaturasJson) {
        if (assinaturasJson == null || assinaturasJson.isBlank()) {
            return List.of();
        }
        return json.readValue(assinaturasJson, new TypeReference<List<Assinatura>>() {
        });
    }

    private List<FundoCertificadoPdf.AssinaturaImagem> assinaturasComImagem(String assinaturasJson) {
        return lerAssinaturas(assinaturasJson).stream().map(a -> new FundoCertificadoPdf.AssinaturaImagem(a.nome(),
                a.cargo(), a.arquivoId() == null ? null
                        : arquivos.findById(a.arquivoId()).map(arquivoService::conteudo).orElse(null)))
                .toList();
    }

    private String assinaturas(String assinaturasJson) {
        List<String[]> linhas = lerAssinaturas(assinaturasJson).stream().map(a -> new String[] {
                a.arquivoId() == null ? null
                        : arquivos.findById(a.arquivoId())
                                .map(arq -> "data:" + arq.getContentType() + ";base64,"
                                        + Base64.getEncoder().encodeToString(arquivoService.conteudo(arq)))
                                .orElse(null),
                a.nome(), a.cargo() }).toList();
        return tabelaAssinaturas(linhas);
    }

    /** linhas: [srcImagemOuNulo, nome, cargo]. */
    private static String tabelaAssinaturas(List<String[]> linhas) {
        if (linhas.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("<table class=\"assinaturas\"><tr>");
        for (String[] a : linhas) {
            sb.append("<td>");
            if (a[0] != null) {
                sb.append("<img src=\"").append(a[0]).append("\" alt=\"\"/><br/>");
            }
            sb.append("<div class=\"linha\"><strong>").append(esc(a[1])).append("</strong>");
            if (a[2] != null && !a[2].isBlank()) {
                sb.append("<br/><span class=\"cargo\">").append(esc(a[2])).append("</span>");
            }
            sb.append("</div></td>");
        }
        return sb.append("</tr></table>").toString();
    }

    private String programacao(Evento e) {
        List<SessaoEvento> lista = sessoes.findByEventoIdOrderByOrdemAscInicioAscIdAsc(e.getId());
        if (lista.isEmpty()) {
            String descricao = e.getDescricao() == null ? ""
                    : Jsoup.clean(e.getDescricao(), Safelist.basic().removeTags("a"));
            return "<div class=\"programacao-descricao\">" + descricao + "</div>";
        }
        StringBuilder sb = new StringBuilder("<table class=\"programacao\"><thead><tr><th>Data</th><th>Atividade</th>"
                + "<th>Carga</th></tr></thead><tbody>");
        for (SessaoEvento s : lista) {
            sb.append("<tr><td>").append(s.getInicio().format(DATA_CURTA)).append("</td><td>").append(esc(s.getTitulo()))
                    .append("</td><td>").append(esc(ContextoEmail.cargaHoraria(s.getCargaHoraria()))).append("</td></tr>");
        }
        return sb.append("</tbody></table>").toString();
    }

    private static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }
}
