package com.nexordem.logotipo;

import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.springframework.stereotype.Component;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXParseException;

import com.nexordem.exceptions.NegocioException;

/**
 * Sanitiza SVG enviado pelo cliente antes de salvar (protecao contra XSS e XXE).
 * <ul>
 * <li>parser XML sem DOCTYPE, entidades nem acesso externo (XXE / billion laughs);</li>
 * <li>so elementos de uma lista branca de desenho (script, foreignObject, animate, set, iframe... saem);</li>
 * <li>atributos de evento (on*) saem; href so interno (#id) ou imagem embutida data:image/png|jpeg|webp;</li>
 * <li>valores com javascript:, vbscript:, expression(), @import ou url() externo saem.</li>
 * </ul>
 */
@Component
public class SanitizadorSvg {

    static final String SVG_NS = "http://www.w3.org/2000/svg";
    static final String XLINK_NS = "http://www.w3.org/1999/xlink";

    private static final Set<String> ELEMENTOS = Set.of("svg", "g", "path", "rect", "circle", "ellipse", "line",
            "polyline", "polygon", "text", "tspan", "textPath", "defs", "linearGradient", "radialGradient", "stop",
            "clipPath", "mask", "pattern", "use", "symbol", "title", "desc", "style", "image", "filter",
            "feGaussianBlur", "feOffset", "feBlend", "feColorMatrix", "feComposite", "feFlood", "feMerge",
            "feMergeNode", "feMorphology", "feDropShadow", "marker", "switch");

    /** Elementos removidos mas cujo conteudo (desenho) e mantido. */
    private static final Set<String> DESEMBRULHAR = Set.of("a");

    private static final Pattern PERIGOSO = Pattern.compile(
            "(?i)(javascript\\s*:|vbscript\\s*:|data\\s*:\\s*text/html|expression\\s*\\(|@import|behavior\\s*:|-moz-binding)");
    /** url(...) que nao aponte para um id do proprio documento. */
    private static final Pattern URL_EXTERNA = Pattern.compile("(?i)url\\s*\\(\\s*['\"]?\\s*(?!#)");
    private static final Pattern IMAGEM_EMBUTIDA = Pattern.compile(
            "(?i)^\\s*data:image/(png|jpe?g|webp);base64,[a-z0-9+/=\\s]+$");

    public record Resultado(byte[] svg, Integer larguraPx, Integer alturaPx, List<String> removidos) {
    }

    /** DOCTYPE simples (sem subconjunto interno), comum em SVG exportado pelo Illustrator. */
    private static final Pattern DOCTYPE_SIMPLES = Pattern.compile("<!DOCTYPE[^\\[>]*>", Pattern.CASE_INSENSITIVE);

    public Resultado sanitizar(byte[] conteudo) {
        // DOCTYPE com subconjunto interno (entidades) continua proibido pelo parser
        String texto = new String(conteudo, StandardCharsets.UTF_8);
        String semDoctype = DOCTYPE_SIMPLES.matcher(texto).replaceFirst("");
        Document doc = ler(semDoctype.getBytes(StandardCharsets.UTF_8));
        Element raiz = doc.getDocumentElement();
        if (raiz == null || !"svg".equals(nomeLocal(raiz)) || !SVG_NS.equals(raiz.getNamespaceURI())) {
            throw new NegocioException("SVG_INVALIDO", "O arquivo não é um SVG válido.");
        }
        List<String> removidos = new ArrayList<>();
        limpar(raiz, removidos);
        int[] dimensoes = dimensoes(raiz);
        // sem width/height o tamanho intrinseco fica indefinido (img e renderizador): usa o do viewBox
        if (dimensoes[0] > 0 && dimensoes[1] > 0 && (raiz.getAttribute("width").isBlank()
                || raiz.getAttribute("height").isBlank() || raiz.getAttribute("width").contains("%"))) {
            raiz.setAttribute("width", String.valueOf(dimensoes[0]));
            raiz.setAttribute("height", String.valueOf(dimensoes[1]));
        }
        return new Resultado(escrever(doc), dimensoes[0] > 0 ? dimensoes[0] : null,
                dimensoes[1] > 0 ? dimensoes[1] : null, List.copyOf(removidos));
    }

    private void limpar(Element el, List<String> removidos) {
        limparAtributos(el, removidos);
        Node filho = el.getFirstChild();
        while (filho != null) {
            Node proximo = filho.getNextSibling();
            switch (filho.getNodeType()) {
                case Node.ELEMENT_NODE -> {
                    Element f = (Element) filho;
                    String nome = nomeLocal(f);
                    boolean doSvg = SVG_NS.equals(f.getNamespaceURI());
                    if (doSvg && DESEMBRULHAR.contains(nome)) {
                        // move os filhos para o lugar do <a>; eles serao visitados em seguida
                        Node primeiro = f.getFirstChild();
                        while (f.getFirstChild() != null) {
                            el.insertBefore(f.getFirstChild(), f);
                        }
                        el.removeChild(f);
                        removidos.add(nome);
                        if (primeiro != null) {
                            proximo = primeiro;
                        }
                    } else if (!doSvg || !ELEMENTOS.contains(nome)) {
                        el.removeChild(f);
                        removidos.add(nome);
                    } else if ("style".equals(nome) && (PERIGOSO.matcher(f.getTextContent()).find()
                            || URL_EXTERNA.matcher(f.getTextContent()).find())) {
                        el.removeChild(f);
                        removidos.add("style");
                    } else {
                        limpar(f, removidos);
                    }
                }
                case Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
                    // texto e permitido (conteudo de <text>, <title>, <style> ja verificado)
                }
                default -> el.removeChild(filho); // comentarios, instrucoes de processamento, entidades
            }
            filho = proximo;
        }
    }

    private void limparAtributos(Element el, List<String> removidos) {
        NamedNodeMap attrs = el.getAttributes();
        List<Attr> remover = new ArrayList<>();
        for (int i = 0; i < attrs.getLength(); i++) {
            Attr a = (Attr) attrs.item(i);
            String nome = nomeLocal(a).toLowerCase(Locale.ROOT);
            String ns = a.getNamespaceURI();
            String valor = a.getValue();
            boolean ok;
            if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(ns)) {
                ok = true; // declaracoes de namespace
            } else if (nome.startsWith("on")) {
                ok = false;
            } else if ("href".equals(nome) && (ns == null || XLINK_NS.equals(ns))) {
                ok = valor.trim().startsWith("#")
                        || ("image".equals(nomeLocal(el)) && IMAGEM_EMBUTIDA.matcher(valor).matches());
            } else if (ns != null && !XMLConstants.XML_NS_URI.equals(ns)) {
                ok = false; // atributos de outros namespaces (inkscape, sodipodi...)
            } else {
                ok = !PERIGOSO.matcher(valor).find() && !URL_EXTERNA.matcher(valor).find();
            }
            if (!ok) {
                remover.add(a);
            }
        }
        for (Attr a : remover) {
            el.removeAttributeNode(a);
            removidos.add("@" + a.getName());
        }
    }

    /** Largura e altura em px: atributos width/height ou o viewBox. */
    static int[] dimensoes(Element svg) {
        int w = numero(svg.getAttribute("width"));
        int h = numero(svg.getAttribute("height"));
        String vb = svg.getAttribute("viewBox").trim();
        if ((w <= 0 || h <= 0) && !vb.isEmpty()) {
            String[] p = vb.split("[\\s,]+");
            if (p.length == 4) {
                w = (int) Math.round(Double.parseDouble(p[2]));
                h = (int) Math.round(Double.parseDouble(p[3]));
            }
        }
        return new int[] { w, h };
    }

    private static int numero(String v) {
        if (v == null || !v.trim().matches("[0-9.]+(px)?")) {
            return 0;
        }
        return (int) Math.round(Double.parseDouble(v.trim().replace("px", "")));
    }

    private static String nomeLocal(Node n) {
        return n.getLocalName() != null ? n.getLocalName() : n.getNodeName();
    }

    private static Document ler(byte[] conteudo) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            b.setErrorHandler(new ErrorHandler() {
                @Override
                public void warning(SAXParseException e) {
                }

                @Override
                public void error(SAXParseException e) throws SAXParseException {
                    throw e;
                }

                @Override
                public void fatalError(SAXParseException e) throws SAXParseException {
                    throw e;
                }
            });
            return b.parse(new ByteArrayInputStream(conteudo));
        } catch (Exception e) {
            throw new NegocioException("SVG_INVALIDO",
                    "Não foi possível ler o SVG. Exporte novamente como SVG simples (sem DOCTYPE ou entidades).");
        }
    }

    private static byte[] escrever(Document doc) {
        try {
            TransformerFactory tf = TransformerFactory.newInstance();
            tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            Transformer t = tf.newTransformer();
            t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            StringWriter w = new StringWriter();
            t.transform(new DOMSource(doc), new StreamResult(w));
            return w.toString().getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao gravar o SVG sanitizado", e);
        }
    }
}
