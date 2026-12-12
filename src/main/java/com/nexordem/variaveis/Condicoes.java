package com.nexordem.variaveis;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * Trechos que so aparecem quando uma variavel tem valor, nos templates do editor:
 * <ul>
 * <li>secoes no texto: {@code {{#evento.linkTransmissao}}...{{/evento.linkTransmissao}}} (e {@code {{^x}}} para
 * "quando estiver vazio");</li>
 * <li>blocos marcados no editor ("Exibir so se..."): a classe {@code nx-se-evento__linkTransmissao} (ou
 * {@code nx-senao-...}) no bloco; o ponto do nome vira "__" porque o editor nao aceita ponto em classe.</li>
 * </ul>
 * Uma variavel "tem valor" quando o texto ou o bruto dela nao esta vazio.
 */
public final class Condicoes {

    public static final String PREFIXO_SE = "nx-se-";
    public static final String PREFIXO_SENAO = "nx-senao-";

    private static final Pattern SECAO = Pattern.compile(
            "\\{\\{\\s*([#^])\\s*([A-Za-z][\\w.]*)\\s*\\}\\}(.*?)\\{\\{\\s*/\\s*\\2\\s*\\}\\}", Pattern.DOTALL);
    private static final Pattern CLASSE = Pattern.compile("\\bnx-(?:se|senao)-([A-Za-z][\\w]*)");

    private Condicoes() {
    }

    /** Aplica as secoes e os blocos condicionais. */
    public static String aplicar(String html, Map<String, String> valores, Map<String, String> brutos) {
        if (html == null) {
            return "";
        }
        return blocos(secoes(html, valores, brutos), valores, brutos);
    }

    /** Resolve as secoes (inclusive umas dentro das outras). */
    public static String secoes(String texto, Map<String, String> valores, Map<String, String> brutos) {
        if (texto == null || !texto.contains("{{")) {
            return texto == null ? "" : texto;
        }
        String atual = texto;
        for (int i = 0; i < 10; i++) {
            Matcher m = SECAO.matcher(atual);
            StringBuilder sb = new StringBuilder();
            boolean achou = false;
            while (m.find()) {
                achou = true;
                boolean tem = temValor(m.group(2), valores, brutos);
                boolean mostra = "#".equals(m.group(1)) ? tem : !tem;
                m.appendReplacement(sb, Matcher.quoteReplacement(mostra ? m.group(3) : ""));
            }
            m.appendTail(sb);
            atual = sb.toString();
            if (!achou) {
                break;
            }
        }
        return atual;
    }

    /** Remove os blocos marcados cuja condicao nao vale. */
    public static String blocos(String html, Map<String, String> valores, Map<String, String> brutos) {
        if (html == null || (!html.contains(PREFIXO_SE) && !html.contains(PREFIXO_SENAO))) {
            return html;
        }
        Document d = Jsoup.parse(html);
        d.outputSettings().prettyPrint(false);
        boolean mudou = false;
        for (Element el : d.select("[class*=" + PREFIXO_SE + "], [class*=" + PREFIXO_SENAO + "]")) {
            if (el.parent() == null) {
                continue; // ja saiu junto com um bloco de fora
            }
            for (String c : el.classNames()) {
                boolean se = c.startsWith(PREFIXO_SE);
                boolean senao = c.startsWith(PREFIXO_SENAO);
                if (!se && !senao || c.endsWith("-outlook")) {
                    continue;
                }
                String nome = nomeDaClasse(c.substring(se ? PREFIXO_SE.length() : PREFIXO_SENAO.length()));
                boolean tem = temValor(nome, valores, brutos);
                if (se != tem) {
                    el.remove();
                    mudou = true;
                    break;
                }
            }
        }
        return mudou ? d.outerHtml() : html;
    }

    /** Variaveis usadas nas condicoes (secoes e blocos), para a validacao. */
    public static Set<String> nomes(String html) {
        Set<String> r = new LinkedHashSet<>(Secoes.nomes(html == null ? "" : html));
        if (html != null) {
            Matcher m = CLASSE.matcher(html);
            while (m.find()) {
                String n = m.group(1);
                if (n.endsWith("-outlook")) {
                    continue;
                }
                r.add(nomeDaClasse(n));
            }
        }
        return r;
    }

    public static String classe(String variavel, boolean seVazio) {
        return (seVazio ? PREFIXO_SENAO : PREFIXO_SE) + variavel.replace(".", "__");
    }

    static String nomeDaClasse(String sufixo) {
        return sufixo.replace("__", ".");
    }

    static boolean temValor(String nome, Map<String, String> valores, Map<String, String> brutos) {
        String v = brutos != null && brutos.containsKey(nome) ? brutos.get(nome) : valores.get(nome);
        return v != null && !v.isBlank();
    }
}
