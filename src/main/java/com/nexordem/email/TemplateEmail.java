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
            new Variavel("comissao.nome", "Comissão organizadora", "Comissão de Direito Digital"),
            new Variavel("certificado.codigo", "Código de validação do certificado", "8F2K-91QX-7TZ3"),
            new Variavel("certificado.urlValidacao", "Link de validação do certificado", "https://exemplo/validar/8F2K-91QX-7TZ3"));

    /** Variaveis cujo valor e HTML gerado pelo sistema (nao escapado). */
    public static final List<String> BRUTAS = List.of("inscricao.qrcode", "inscricao.orientacao");

    private static final Pattern TRIPLA = Pattern.compile("\\{\\{\\{\\s*([^}]*?)\\s*\\}\\}\\}");
    private static final Pattern E_COMERCIAL = Pattern.compile("\\{\\{&\\s*");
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
    public String corpo(String template, Map<String, String> valores, Map<String, String> brutos, String unidade) {
        return layout(executar(template, valores, brutos), unidade, false);
    }

    /**
     * Corpo de comunicado (campanha): igual ao {@link #corpo}, com o link de descadastro no rodape. O endereco
     * do link entra no envio, no lugar de {@link #LINK_DESCADASTRO}.
     */
    public String corpoComunicado(String template, Map<String, String> valores, Map<String, String> brutos,
            String unidade) {
        return layout(executar(template, valores, brutos), unidade, true);
    }

    /** Marca trocada pelo link de descadastro de cada mensagem na hora do envio. */
    public static final String LINK_DESCADASTRO = "NEXLINKDESCADASTRO";

    private String executar(String template, Map<String, String> valores, Map<String, String> brutos) {
        String t = neutralizar(template);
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

    private static String layout(String conteudo, String unidade, boolean comDescadastro) {
        String rodape = unidade == null || unidade.isBlank() ? "" : HtmlUtils.htmlEscape(unidade);
        String descadastro = comDescadastro ? "<br><a href=\"" + LINK_DESCADASTRO
                + "\" style=\"color:#6b7280;\">Não quero mais receber comunicados</a>" : "";
        return """
                <!DOCTYPE html>
                <html lang="pt-BR"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width">
                </head><body style="margin:0;padding:0;background:#f3f4f6;">
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#f3f4f6;padding:24px 0;">
                <tr><td align="center">
                <table role="presentation" width="600" cellpadding="0" cellspacing="0" style="max-width:600px;width:100%;background:#ffffff;border-radius:12px;">
                <tr><td style="padding:28px 32px;font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.5;color:#1f2937;">
                """ + conteudo + """
                </td></tr>
                <tr><td style="padding:16px 32px;border-top:1px solid #e5e7eb;font-family:Arial,Helvetica,sans-serif;font-size:12px;color:#6b7280;">
                """ + rodape + """
                <br>Mensagem automática enviada pelo Nexordem.""" + descadastro + """
                </td></tr>
                </table></td></tr></table></body></html>""";
    }
}
