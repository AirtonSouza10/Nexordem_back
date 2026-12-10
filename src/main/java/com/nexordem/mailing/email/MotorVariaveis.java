package com.nexordem.mailing.email;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.parser.Parser;
import org.springframework.web.util.HtmlUtils;

/**
 * Variaveis do mailing, na mesma sintaxe dos modelos de eventos ({{contato.nome}}), com valor padrao
 * opcional: {{contato.primeiroNome | "Prezado(a)"}}. Os valores sao escapados; so as variaveis "brutas"
 * geradas pelo sistema (ex.: unidade.logo) entram como HTML.
 * <p>
 * A troca e feita por expressao regular (e nao pelo Mustache) porque o HTML do editor e um documento inteiro,
 * com CSS e comentarios condicionais do Outlook, que o Mustache poderia interpretar.
 */
public final class MotorVariaveis {

    /** {{nome}} ou {{nome | "padrao"}} (o editor pode gravar as aspas como &quot;). */
    public static final Pattern VARIAVEL = Pattern.compile(
            "\\{\\{\\s*([A-Za-z][\\w.]*)\\s*(?:\\|\\s*(?:\"([^\"]*)\"|&quot;(.*?)&quot;)\\s*)?\\}\\}");
    /** Variavel gravada codificada num href (%7B%7Blink.descadastro%7D%7D). */
    private static final Pattern CODIFICADA = Pattern.compile("(?i)%7B%7B(.{1,120}?)%7D%7D");

    private MotorVariaveis() {
    }

    /** Volta para {{...}} as variaveis que o navegador codificou em enderecos. */
    public static String decodificar(String html) {
        if (html == null || !html.contains("%")) {
            return html == null ? "" : html;
        }
        Matcher m = CODIFICADA.matcher(html);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String dentro;
            try {
                dentro = URLDecoder.decode(m.group(1).replace("+", "%2B"), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                dentro = m.group(1);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement("{{" + dentro + "}}"));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Preenche um HTML: valores escapados, brutos como estao. */
    public static String html(String html, Map<String, String> valores, Map<String, String> brutos) {
        Matcher m = VARIAVEL.matcher(decodificar(html));
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String nome = m.group(1);
            String r;
            if (brutos.containsKey(nome)) {
                r = brutos.get(nome);
            } else {
                String v = valores.get(nome);
                if (v == null || v.isBlank()) {
                    v = padrao(m);
                }
                r = HtmlUtils.htmlEscape(v == null ? "" : v, "UTF-8");
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(r == null ? "" : r));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Preenche um texto puro (assunto, pre-header): sem escape e numa linha. */
    public static String texto(String texto, Map<String, String> valores) {
        if (texto == null) {
            return "";
        }
        Matcher m = VARIAVEL.matcher(texto);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = valores.get(m.group(1));
            if (v == null || v.isBlank()) {
                v = padrao(m);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(v == null ? "" : v));
        }
        m.appendTail(sb);
        return sb.toString().replaceAll("[\\r\\n\\t]+", " ").replaceAll(" {2,}", " ").trim();
    }

    /** Nomes das variaveis usadas, na ordem em que aparecem. */
    public static Set<String> usadas(String html) {
        Set<String> nomes = new LinkedHashSet<>();
        Matcher m = VARIAVEL.matcher(decodificar(html));
        while (m.find()) {
            nomes.add(m.group(1));
        }
        return nomes;
    }

    private static String padrao(Matcher m) {
        if (m.group(2) != null) {
            return Parser.unescapeEntities(m.group(2), false);
        }
        return m.group(3) == null ? null : Parser.unescapeEntities(m.group(3), false);
    }
}
