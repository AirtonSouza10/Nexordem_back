package com.nexordem.variaveis;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.parser.Parser;
import org.springframework.web.util.HtmlUtils;

/**
 * Engine unica das variaveis ({{participante.nome}}) dos e-mails do mailing, dos e-mails dos eventos e dos
 * certificados. Aceita formatacoes e valor padrao, da esquerda para a direita:
 * {@code {{evento.dataInicio | data:"dd 'de' MMMM"}}}, {@code {{participante.nome | maiusculas}}},
 * {@code {{contato.primeiroNome | "Prezado(a)"}}} (ver {@link Formatadores}). Os valores sao escapados; so as
 * variaveis "brutas" geradas pelo sistema (ex.: unidade.logo) entram como HTML.
 * <p>
 * A troca e feita por expressao regular (e nao pelo Mustache) porque o HTML do editor e um documento inteiro,
 * com CSS e comentarios condicionais do Outlook, que o Mustache poderia interpretar. Os modelos antigos em
 * Mustache (com secoes {{#x}}...{{/x}}) usam {@link #preResolver} para ganhar as formatacoes.
 */
public final class MotorVariaveis {

    /** Texto entre aspas; o editor pode gravar as aspas como &quot;. */
    private static final String ARG = "(?:\"[^\"]*\"|&quot;.*?&quot;)";
    private static final String FILTRO = "\\|\\s*(?:[A-Za-z]+(?:\\s*:\\s*" + ARG + ")?|" + ARG + ")\\s*";

    /** {{nome}}, {{nome | "padrao"}}, {{nome | data:"dd/MM/yyyy" | maiusculas}}. Grupo 1: nome; 2: filtros. */
    public static final Pattern VARIAVEL = Pattern
            .compile("\\{\\{\\s*([A-Za-z][\\w.]*)\\s*((?:" + FILTRO + ")*)\\}\\}");

    private static final Pattern UM_FILTRO = Pattern.compile("\\|\\s*(?:([A-Za-z]+)(?:\\s*:\\s*(?:\"([^\"]*)\"|&quot;(.*?)&quot;))?"
            + "|\"([^\"]*)\"|&quot;(.*?)&quot;)");

    /** Variavel gravada codificada num href (%7B%7Blink.descadastro%7D%7D). */
    private static final Pattern CODIFICADA = Pattern.compile("(?i)%7B%7B(.{1,120}?)%7D%7D");

    /** Prefixo das chaves geradas por {@link #preResolver}. */
    public static final String PREFIXO_EXPRESSAO = "nexexpr";

    /** Uma variavel usada num texto, com as formatacoes. */
    public record Expressao(String nome, List<Formatadores.Filtro> filtros, String original) {
    }

    /** Resultado de {@link #preResolver}: template com as expressoes trocadas e os valores calculados. */
    public record PreResolvido(String template, Map<String, String> valores) {
    }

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

    /** Preenche um HTML: valores escapados (com as formatacoes), brutos como estao. */
    public static String html(String html, Map<String, String> valores, Map<String, String> brutos) {
        Matcher m = VARIAVEL.matcher(decodificar(html));
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String nome = m.group(1);
            String r;
            if (brutos.containsKey(nome)) {
                r = brutos.get(nome);
            } else {
                r = HtmlUtils.htmlEscape(valor(nome, m.group(2), valores), "UTF-8");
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
            m.appendReplacement(sb, Matcher.quoteReplacement(valor(m.group(1), m.group(2), valores)));
        }
        m.appendTail(sb);
        return sb.toString().replaceAll("[\\r\\n\\t]+", " ").replaceAll(" {2,}", " ").trim();
    }

    /**
     * Para os modelos em Mustache: troca cada variavel com formatacao por {{nexexpr.vN}} e calcula o valor. As
     * variaveis simples ficam como estao (secoes {{#x}} continuam funcionando).
     */
    public static PreResolvido preResolver(String template, Map<String, String> valores) {
        String t = template == null ? "" : template;
        Map<String, String> r = new LinkedHashMap<>(valores);
        Matcher m = VARIAVEL.matcher(t);
        StringBuilder sb = new StringBuilder();
        int k = 0;
        while (m.find()) {
            if (m.group(2) == null || m.group(2).isBlank()) {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group()));
                continue;
            }
            String chave = PREFIXO_EXPRESSAO + ".v" + (k++);
            r.put(chave, valor(m.group(1), m.group(2), valores));
            m.appendReplacement(sb, Matcher.quoteReplacement("{{" + chave + "}}"));
        }
        m.appendTail(sb);
        return new PreResolvido(sb.toString(), r);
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

    /** Variaveis usadas com as formatacoes, na ordem em que aparecem. */
    public static List<Expressao> expressoes(String texto) {
        List<Expressao> r = new ArrayList<>();
        Matcher m = VARIAVEL.matcher(decodificar(texto));
        while (m.find()) {
            r.add(new Expressao(m.group(1), filtros(m.group(2)), m.group()));
        }
        return r;
    }

    public static List<Formatadores.Filtro> filtros(String texto) {
        List<Formatadores.Filtro> r = new ArrayList<>();
        if (texto == null || texto.isBlank()) {
            return r;
        }
        Matcher f = UM_FILTRO.matcher(texto);
        while (f.find()) {
            if (f.group(1) != null) {
                String arg = f.group(2) != null ? f.group(2)
                        : f.group(3) != null ? Parser.unescapeEntities(f.group(3), false) : null;
                r.add(new Formatadores.Filtro(f.group(1), arg));
            } else {
                String padrao = f.group(4) != null ? f.group(4) : Parser.unescapeEntities(f.group(5), false);
                r.add(new Formatadores.Filtro(null, padrao));
            }
        }
        return r;
    }

    /** Valor da variavel com as formatacoes aplicadas (nunca nulo). */
    public static String valor(String nome, String filtros, Map<String, String> valores) {
        String v = valores.get(nome);
        if (filtros == null || filtros.isBlank()) {
            return v == null ? "" : v;
        }
        return Formatadores.aplicar(v, valores.get(nome + Formatadores.BRUTO), filtros(filtros));
    }
}
