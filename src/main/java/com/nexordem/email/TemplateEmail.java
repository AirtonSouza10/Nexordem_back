package com.nexordem.email;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.parser.Parser;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.nexordem.exceptions.NegocioException;
import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.MustacheException;

/**
 * Processa os modelos de e-mail (sintaxe Mustache: {{participante.nome}}). Os valores sao sempre escapados;
 * so as variaveis "brutas" geradas pelo sistema (QR code, orientacao) entram como HTML. O resultado passa por
 * uma lista branca de tags (jsoup) antes de ir para a fila.
 */
@Component
public class TemplateEmail {

    public record Variavel(String nome, String descricao, String exemplo) {
    }

    /** Variaveis oferecidas no editor (e usadas na pre-visualizacao ficticia). */
    public static final List<Variavel> VARIAVEIS = List.of(
            new Variavel("participante.nome", "Nome completo", "Maria Aparecida Souza"),
            new Variavel("participante.primeiroNome", "Primeiro nome", "Maria"),
            new Variavel("participante.cpf", "CPF mascarado", "***.456.789-**"),
            new Variavel("participante.oab", "Número da OAB", "12345/DF"),
            new Variavel("participante.email", "E-mail", "maria@exemplo.com.br"),
            new Variavel("evento.titulo", "Título do evento", "Seminário de Direito Digital"),
            new Variavel("evento.dataInicio", "Data de início por extenso", "7 de dezembro de 2026"),
            new Variavel("evento.horaInicio", "Hora de início", "19:00"),
            new Variavel("evento.dataFim", "Data de término por extenso", "7 de dezembro de 2026"),
            new Variavel("evento.horaFim", "Hora de término", "22:00"),
            new Variavel("evento.local", "Local", "Auditório da Subseção"),
            new Variavel("evento.endereco", "Endereço", "QNM 1, Ceilândia - DF"),
            new Variavel("evento.linkTransmissao", "Link da transmissão (online)", ""),
            new Variavel("evento.cargaHoraria", "Carga horária", "3 horas"),
            new Variavel("evento.link", "Página pública do evento", "https://exemplo/agenda/seminario"),
            new Variavel("evento.instrucoesPagamento", "Instruções de pagamento", "PIX: eventos@exemplo.com.br"),
            new Variavel("inscricao.codigo", "Código da inscrição", "EVT-7K3P9Q"),
            new Variavel("inscricao.situacao", "Situação da inscrição", "Confirmada"),
            new Variavel("inscricao.categoria", "Categoria do participante", "Advogado(a)"),
            new Variavel("inscricao.valor", "Valor a pagar", "R$ 80,00"),
            new Variavel("inscricao.motivo", "Motivo do cancelamento/recusa", ""),
            new Variavel("inscricao.linkConsulta", "Link de \"Minha inscrição\"", "https://exemplo/minha-inscricao"),
            new Variavel("inscricao.orientacao", "Próximo passo conforme a situação (pagar, enviar comprovante...)", ""),
            new Variavel("inscricao.qrcode", "QR code da inscrição (para o check-in)", ""),
            new Variavel("unidade.nome", "Unidade organizadora", "Subseção de Ceilândia"),
            new Variavel("unidade.logo", "Logotipo da unidade (imagem)", ""),
            new Variavel("comissao.nome", "Comissão organizadora", "Comissão de Direito Digital"),
            new Variavel("certificado.codigo", "Código de validação do certificado", "8F2K-91QX-7TZ3"),
            new Variavel("certificado.urlValidacao", "Link de validação do certificado", "https://exemplo/validar/8F2K-91QX-7TZ3"));

    /** Variaveis cujo valor e HTML gerado pelo sistema (nao escapado). */
    public static final List<String> BRUTAS = List.of("inscricao.qrcode", "inscricao.orientacao", "unidade.logo");

    private static final Pattern TRIPLA = Pattern.compile("\\{\\{\\{\\s*([^}]*?)\\s*\\}\\}\\}");
    private static final Pattern E_COMERCIAL = Pattern.compile("\\{\\{&\\s*");
    /** Variavel com valor padrao: {{contato.primeiroNome | "Prezado(a)"}}. */
    public static final Pattern COM_PADRAO = Pattern
            .compile("\\{\\{\\s*([A-Za-z][\\w.]*)\\s*\\|\\s*(?:\"([^\"]*)\"|&quot;(.*?)&quot;)\\s*\\}\\}");
    private static final Safelist LISTA = Safelist.relaxed()
            .addTags("hr", "center", "font")
            .addAttributes(":all", "align")
            .addAttributes("img", "width", "height", "style")
            .addProtocols("img", "src", "cid", "data");

    private final Mustache.Compiler compilador = Mustache.compiler().defaultValue("").escapeHTML(true);

    /** Confere a sintaxe ao salvar o modelo. */
    public void validar(String template) {
        try {
            compilador.compile(neutralizar(template));
        } catch (MustacheException e) {
            throw new NegocioException("MODELO_INVALIDO", "Modelo com variável mal escrita: " + e.getMessage());
        }
    }

    /** Assunto: texto puro (sem tags), com as variaveis preenchidas. */
    public String assunto(String template, Map<String, String> valores) {
        String html = executar(template, valores, Map.of());
        String texto = Parser.unescapeEntities(Jsoup.parse(html).text(), false).replaceAll("\\s+", " ").trim();
        return texto.length() > 250 ? texto.substring(0, 250) : texto;
    }

    /** Corpo pronto para envio: variaveis, lista branca de tags, variaveis brutas e o layout padrao. */
    public String corpo(String template, Map<String, String> valores, Map<String, String> brutos,
            MarcaEmail.Marca marca) {
        return layout(executar(template, valores, brutos), marca, false);
    }

    /**
     * Corpo de comunicado (campanha): igual ao {@link #corpo}, com o link de descadastro no rodape. O endereco
     * do link entra no envio, no lugar de {@link #LINK_DESCADASTRO}.
     */
    public String corpoComunicado(String template, Map<String, String> valores, Map<String, String> brutos,
            MarcaEmail.Marca marca) {
        return layout(executar(template, valores, brutos), marca, true);
    }

    /** Marca trocada pelo link de descadastro de cada mensagem na hora do envio. */
    public static final String LINK_DESCADASTRO = "NEXLINKDESCADASTRO";

    private String executar(String template, Map<String, String> valores, Map<String, String> brutos) {
        String t = template == null ? "" : template;
        // valor padrao: resolve aqui e entrega ao Mustache como uma variavel comum (com escape)
        Map<String, String> comPadroes = new LinkedHashMap<>(valores);
        Matcher mp = COM_PADRAO.matcher(t);
        StringBuilder sb = new StringBuilder();
        int k = 0;
        while (mp.find()) {
            String valor = valores.get(mp.group(1));
            String padrao = mp.group(2) != null ? mp.group(2) : Parser.unescapeEntities(mp.group(3), false);
            String chave = "nexpadrao.v" + (k++);
            comPadroes.put(chave, valor == null || valor.isBlank() ? padrao : valor);
            mp.appendReplacement(sb, Matcher.quoteReplacement("{{" + chave + "}}"));
        }
        mp.appendTail(sb);
        t = neutralizar(sb.toString());
        valores = comPadroes;
        Map<String, String> marcas = new LinkedHashMap<>();
        int n = 0;
        for (String nome : BRUTAS) {
            String marca = "NEXRAWVAR" + (n++) + "X";
            Matcher m = Pattern.compile("\\{\\{\\s*" + Pattern.quote(nome) + "\\s*\\}\\}").matcher(t);
            if (m.find()) {
                t = m.replaceAll(marca);
                marcas.put(marca, brutos.getOrDefault(nome, ""));
            }
        }
        String html;
        try {
            html = compilador.compile(t).execute(aninhar(valores));
        } catch (MustacheException e) {
            throw new NegocioException("MODELO_INVALIDO", "Modelo com variável mal escrita: " + e.getMessage());
        }
        html = Jsoup.clean(html, "", LISTA, new Document.OutputSettings().prettyPrint(false));
        for (var e : marcas.entrySet()) {
            html = html.replace(e.getKey(), e.getValue());
        }
        return html;
    }

    /** {{{x}}} e {{&x}} desligariam o escape: viram {{x}}. Parciais ({{>x}}) nao tem carregador e dao erro. */
    private static String neutralizar(String template) {
        String t = template == null ? "" : template;
        t = COM_PADRAO.matcher(t).replaceAll("{{$1}}");
        t = TRIPLA.matcher(t).replaceAll("{{$1}}");
        return E_COMERCIAL.matcher(t).replaceAll("{{");
    }

    /** "evento.titulo" -> {evento: {titulo: ...}} para o Mustache navegar. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> aninhar(Map<String, String> planos) {
        Map<String, Object> raiz = new LinkedHashMap<>();
        for (var e : planos.entrySet()) {
            String[] partes = e.getKey().split("\\.");
            Map<String, Object> atual = raiz;
            for (int i = 0; i < partes.length - 1; i++) {
                atual = (Map<String, Object>) atual.computeIfAbsent(partes[i], k -> new LinkedHashMap<>());
            }
            atual.put(partes[partes.length - 1], e.getValue() == null ? "" : e.getValue());
        }
        return raiz;
    }

    /**
     * Layout padrao: tabelas e CSS inline (compativel com Outlook, Gmail e celulares), cabecalho com o logotipo da
     * unidade (fallback Nexordem), faixa nas cores da marca e rodape com o nome da unidade e "Enviado via
     * Nexordem". Fontes do sistema (clientes de e-mail nao carregam a Inter).
     */
    static String layout(String conteudo, MarcaEmail.Marca marca, boolean comDescadastro) {
        String unidade = marca == null || marca.unidadeNome() == null || marca.unidadeNome().isBlank() ? ""
                : "<strong style=\"color:#0b1b3f;\">" + HtmlUtils.htmlEscape(marca.unidadeNome(), "UTF-8") + "</strong><br>";
        String logo = marca == null ? "" : marca.img();
        String descadastro = comDescadastro ? "<br><a href=\"" + LINK_DESCADASTRO
                + "\" style=\"color:#5b6475;text-decoration:underline;\">Não quero mais receber comunicados</a>"
                : "";
        String fonte = "font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;";
        return """
                <!DOCTYPE html>
                <html lang="pt-BR"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1">
                <meta name="color-scheme" content="light"><meta name="supported-color-schemes" content="light">
                </head><body style="margin:0;padding:0;background:#f4f6fa;">
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background:#f4f6fa;">
                <tr><td align="center" style="padding:24px 12px;">
                <table role="presentation" width="600" cellpadding="0" cellspacing="0" border="0" style="width:100%;max-width:600px;background:#ffffff;border:1px solid #e3e8f0;border-radius:12px;">
                <tr><td style="height:4px;line-height:4px;font-size:0;background:#12a594;border-radius:12px 12px 0 0;">&nbsp;</td></tr>
                <tr><td style="padding:24px 32px 8px 32px;">""" + logo + """
                </td></tr>
                <tr><td style="padding:16px 32px 28px 32px;""" + fonte + """
                font-size:15px;line-height:1.6;color:#111827;">
                """ + conteudo + """
                </td></tr>
                <tr><td style="padding:16px 32px 20px 32px;border-top:1px solid #e3e8f0;background:#f8fafc;border-radius:0 0 12px 12px;""" + fonte + """
                font-size:12px;line-height:1.6;color:#5b6475;">
                """ + unidade + """
                Enviado via <span style="color:#0e7c70;font-weight:600;">Nexordem</span>""" + descadastro + """
                </td></tr>
                </table></td></tr></table></body></html>""";
    }
}
