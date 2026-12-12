package com.nexordem.mailing.email;

import com.nexordem.variaveis.MotorVariaveis;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Comment;
import org.jsoup.nodes.DataNode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Entities;
import org.jsoup.nodes.Node;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;

import com.nexordem.exceptions.NegocioException;

/**
 * Limpa o HTML que vem do editor (documento inteiro gerado pelo MJML). Diferente da lista branca dos modelos de
 * eventos, aqui o documento precisa manter head, style e os comentarios condicionais do Outlook; por isso a
 * limpeza e por lista negra conservadora: remove script, iframe, form e afins, atributos on*, enderecos
 * javascript:/vbscript:/data: (exceto imagens) e CSS com expression()/behavior/@import.
 */
public final class SanitizadorHtmlEmail {

    /** Acima disso o HTML e recusado (o Gmail ja corta mensagens acima de ~102 KB). */
    public static final int TAMANHO_MAXIMO = 1024 * 1024;

    private static final String PROIBIDAS = "script,iframe,frame,frameset,object,embed,applet,form,input,button,"
            + "select,textarea,option,base,svg,math,video,audio,source,track,canvas,noscript,template,portal,"
            + "dialog,param";
    private static final Set<String> ATRIBUTOS_URL = Set.of("href", "src", "action", "formaction", "background",
            "poster", "xlink:href", "lowsrc", "dynsrc", "longdesc", "cite", "data", "codebase", "srcset");
    private static final Pattern PROTOCOLO_OK = Pattern.compile("(?i)^(https?:|mailto:|tel:|cid:|#|/|\\{\\{|%7B%7B).*",
            Pattern.DOTALL);
    private static final Pattern IMAGEM_DATA = Pattern.compile("(?i)^data:image/(png|jpe?g|gif|webp);base64,.*",
            Pattern.DOTALL);
    private static final Pattern CSS_PERIGOSO = Pattern
            .compile("(?i)(expression\\s*\\(|javascript:|vbscript:|behavior\\s*:|-moz-binding|@import(?!\\s+url\\(\\s*['\"]?https://fonts\\.googleapis\\.com/))");
    private static final Pattern COMENTARIO_PERIGOSO = Pattern
            .compile("(?i)(<\\s*(script|iframe|object|embed|form|base|meta\\s+http-equiv)|javascript:|vbscript:|\\son[a-z]+\\s*=)");
    private static final String FONTES = "https://fonts.googleapis.com/";

    private SanitizadorHtmlEmail() {
    }

    public static String limpar(String html) {
        if (html == null || html.isBlank()) {
            throw new NegocioException("EMAIL_VAZIO", "O e-mail está vazio.");
        }
        if (html.length() > TAMANHO_MAXIMO) {
            throw new NegocioException("EMAIL_GRANDE", "O e-mail passa de 1 MB. Reduza o conteúdo ou as imagens embutidas.");
        }
        Document d = Jsoup.parse(MotorVariaveis.decodificar(html));
        d.outputSettings().prettyPrint(false).escapeMode(Entities.EscapeMode.base).charset("UTF-8");
        d.select(PROIBIDAS).remove();
        d.select("meta[http-equiv]").forEach(m -> {
            if (m.attr("http-equiv").toLowerCase(Locale.ROOT).contains("refresh")) {
                m.remove();
            }
        });
        d.select("link").forEach(l -> {
            boolean fonte = "stylesheet".equalsIgnoreCase(l.attr("rel")) && l.attr("href").startsWith(FONTES);
            if (!fonte) {
                l.remove();
            }
        });
        List<Node> remover = new ArrayList<>();
        NodeTraversor.traverse(new NodeVisitor() {
            @Override
            public void head(Node node, int depth) {
                if (node instanceof Element e) {
                    limparAtributos(e);
                } else if (node instanceof DataNode dn && dn.parent() instanceof Element pai
                        && "style".equals(pai.normalName())) {
                    if (CSS_PERIGOSO.matcher(dn.getWholeData()).find()) {
                        dn.setWholeData(CSS_PERIGOSO.matcher(dn.getWholeData()).replaceAll("/*x*/"));
                    }
                } else if (node instanceof Comment c && COMENTARIO_PERIGOSO.matcher(c.getData()).find()) {
                    remover.add(c);
                }
            }

            @Override
            public void tail(Node node, int depth) {
            }
        }, d);
        remover.forEach(Node::remove);
        return d.outerHtml();
    }

    private static void limparAtributos(Element e) {
        List<String> fora = new ArrayList<>();
        for (Attribute a : e.attributes()) {
            String nome = a.getKey().toLowerCase(Locale.ROOT);
            String valor = a.getValue() == null ? "" : a.getValue().trim();
            if (nome.startsWith("on") || nome.equals("formaction") || nome.equals("srcdoc")) {
                fora.add(a.getKey());
            } else if (ATRIBUTOS_URL.contains(nome)) {
                String compacto = valor.replaceAll("[\\s\\u0000-\\u001F]", "");
                boolean ok = compacto.isEmpty() || PROTOCOLO_OK.matcher(compacto).matches()
                        || ("src".equals(nome) && "img".equals(e.normalName()) && IMAGEM_DATA.matcher(compacto).matches());
                if (!ok && !compacto.contains(":")) {
                    ok = true; // endereco relativo, sem protocolo
                }
                if (!ok) {
                    fora.add(a.getKey());
                }
            } else if (nome.equals("style") && CSS_PERIGOSO.matcher(valor).find()) {
                fora.add(a.getKey());
            }
        }
        fora.forEach(e::removeAttr);
    }
}
