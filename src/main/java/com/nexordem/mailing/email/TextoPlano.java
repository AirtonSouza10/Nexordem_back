package com.nexordem.mailing.email;

import java.util.Set;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;

/**
 * Versao texto de um e-mail HTML (parte text/plain da mensagem): blocos viram linhas, links ganham o endereco
 * entre parenteses e o que e invisivel (head, style, pre-header escondido) fica de fora.
 */
public final class TextoPlano {

    private static final Set<String> BLOCOS = Set.of("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "tr", "li",
            "table", "ul", "ol", "blockquote", "section", "header", "footer", "hr");

    private TextoPlano() {
    }

    public static String gerar(String html) {
        Document d = Jsoup.parse(html == null ? "" : html);
        d.select("head, style, script, title").remove();
        d.select("[style~=(?i)display\\s*:\\s*none]").remove();
        StringBuilder sb = new StringBuilder();
        NodeTraversor.traverse(new NodeVisitor() {
            @Override
            public void head(Node node, int depth) {
                if (node instanceof TextNode t) {
                    String s = t.text().replace(' ', ' ');
                    if (!s.isBlank()) {
                        sb.append(s);
                    } else if (sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ' && sb.charAt(sb.length() - 1) != '\n') {
                        sb.append(' ');
                    }
                } else if (node instanceof Element e) {
                    if ("br".equals(e.normalName())) {
                        sb.append('\n');
                    } else if (BLOCOS.contains(e.normalName())) {
                        quebra(sb);
                    } else if ("img".equals(e.normalName()) && !e.attr("alt").isBlank() && e.closest("a") == null) {
                        sb.append('[').append(e.attr("alt").trim()).append(']');
                    }
                }
            }

            @Override
            public void tail(Node node, int depth) {
                if (node instanceof Element e) {
                    if ("a".equals(e.normalName())) {
                        String href = e.attr("href").trim();
                        String texto = e.text().trim();
                        if (href.matches("(?i)^https?://.*") && !texto.equals(href)) {
                            if (texto.isEmpty()) {
                                String alt = e.select("img[alt]").attr("alt").trim();
                                if (!alt.isEmpty()) {
                                    sb.append(alt);
                                }
                            }
                            sb.append(" (").append(href).append(')');
                        }
                    } else if (BLOCOS.contains(e.normalName())) {
                        quebra(sb);
                    }
                }
            }
        }, d.body());
        return sb.toString().replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n[ \\t]+", "\n").replaceAll(" {2,}", " ")
                .replaceAll("\\n{3,}", "\n\n").trim();
    }

    private static void quebra(StringBuilder sb) {
        if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
            sb.append('\n');
        }
    }
}
