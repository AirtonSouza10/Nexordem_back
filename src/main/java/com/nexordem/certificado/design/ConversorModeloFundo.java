package com.nexordem.certificado.design;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.nexordem.certificado.CampoPosicionado;
import com.nexordem.enumerator.OrientacaoCertificado;

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Converte um modelo antigo com imagem de fundo (campos em % desenhados no PDFBox) para o design do editor visual:
 * o mesmo fundo e cada campo na mesma posicao, em mm. Fontes padrao do PDF viram as familias embutidas mais
 * proximas (Times → EB Garamond, Helvetica → Inter). O que nao tem equivalente exato vira aviso.
 */
public final class ConversorModeloFundo {

    /** Design pronto e o que conferir. */
    public record Resultado(ObjectNode design, List<String> avisos) {
    }

    private static final JsonNodeFactory N = JsonNodeFactory.instance;
    private static final double PT_MM = 25.4 / 72;
    private static final double LINHA = 1.2;
    private static final String NOME = "{{participante.nome}}";

    private ConversorModeloFundo() {
    }

    /**
     * @param fundoPdf o fundo e um PDF (senao imagem PNG/JPG)
     * @param proporcaoImagem largura/altura da imagem de fundo (0 se desconhecida ou PDF)
     * @param temVerso o modelo antigo tinha verso em HTML
     */
    public static Resultado converter(OrientacaoCertificado orientacao, UUID fundoId, boolean fundoPdf,
            double proporcaoImagem, List<CampoPosicionado> campos, boolean temVerso) {
        boolean retrato = orientacao == OrientacaoCertificado.RETRATO;
        double w = retrato ? 210 : 297;
        double h = retrato ? 297 : 210;
        List<String> avisos = new ArrayList<>();
        ObjectNode d = N.objectNode();
        d.put("versao", ValidadorDesign.VERSAO);
        d.putObject("pagina").put("largura", w).put("altura", h).put("orientacao", retrato ? "RETRATO" : "PAISAGEM");
        ArrayNode paginas = d.putArray("paginas");
        ObjectNode frente = paginas.addObject().put("id", "frente").put("nome", "Frente");
        ObjectNode fundo = frente.putObject("fundo");
        if (fundoPdf) {
            fundo.put("tipo", "pdf").put("arquivo", "arquivo:" + fundoId);
        } else {
            fundo.put("tipo", "imagem").put("arquivo", "arquivo:" + fundoId).put("ajuste", "cobrir");
            if (proporcaoImagem > 0 && Math.abs(proporcaoImagem / (w / h) - 1) > 0.02) {
                avisos.add("A imagem de fundo não tem a proporção do A4: antes ela era esticada, agora é recortada"
                        + " nas bordas para não distorcer.");
            }
        }
        ArrayNode els = frente.putArray("elementos");
        int n = 0;
        boolean mono = false;
        boolean secoes = false;
        for (CampoPosicionado c : campos) {
            n++;
            double x = mm(c.x(), w);
            double y = mm(c.y(), h);
            double largura = Math.max(1, mm(c.largura(), w));
            double altura = mm(c.altura(), h);
            switch (c.tipo()) {
                case TEXTO -> {
                    String conteudo = c.conteudo() == null ? "" : c.conteudo();
                    mono |= c.fonte() == CampoPosicionado.Fonte.MONO;
                    secoes |= conteudo.contains("{{#") || conteudo.contains("{{^");
                    boolean nome = conteudo.trim().equals(NOME);
                    int linhas = conteudo.split("\n", -1).length;
                    double minima = linhas * c.tamanho() * PT_MM * LINHA + 1;
                    // no PDFBox a 1a linha comeca no topo da caixa; no navegador ha meia entrelinha acima dela
                    double meiaEntrelinha = (LINHA - 1) / 2 * c.tamanho() * PT_MM;
                    ObjectNode e = elemento(els, "campo-" + n, nome ? "Nome do participante" : "Texto " + n, "texto",
                            x, Math.max(0, y - meiaEntrelinha), largura, Math.max(altura, minima));
                    ObjectNode p = e.putObject("props");
                    p.put("texto", escapar(conteudo));
                    estilo(p, c);
                    p.put("vertical", "topo").put("entrelinha", LINHA);
                    if (nome) {
                        p.put("ajuste", "reduzir").put("tamanhoMinimo", Math.max(8, Math.round(c.tamanho() * 0.5)))
                                .put("quebrar", false);
                    } else {
                        p.put("ajuste", "nenhum").put("quebrar", true);
                    }
                }
                case QRCODE -> elemento(els, "qr", "QR code de validação", "qrcode", x, y, largura, largura)
                        .putObject("props").put("conteudo", "{{certificado.urlValidacao}}").put("cor", "#000000");
                case ASSINATURAS -> {
                    ObjectNode p = elemento(els, "assinaturas", "Assinaturas do evento", "assinaturas", x, y, largura,
                            Math.max(altura, 12)).putObject("props");
                    estilo(p, c);
                    p.put("alinhamento", "centro").put("mostrarImagem", true).put("mostrarCargo", true)
                            .put("corLinha", cor(c.cor()));
                }
                case LOGOTIPO -> elemento(els, "logo-" + n, "Logotipo", "logotipo", x, y, largura, Math.max(altura, 5))
                        .putObject("props").put("chave", c.conteudo() == null ? "unidade.logo" : c.conteudo())
                        .put("ajuste", "conter");
            }
        }
        if (mono) {
            avisos.add("Textos em fonte monoespaçada (Courier) passaram para Inter.");
        }
        if (secoes) {
            avisos.add("Há texto com seções condicionais ({{#...}}): confira no editor e use \"Exibir só se\".");
        }
        if (temVerso) {
            ObjectNode verso = paginas.addObject().put("id", "verso").put("nome", "Verso");
            verso.putObject("fundo").put("tipo", "cor").put("cor", "#ffffff");
            ArrayNode ev = verso.putArray("elementos");
            ObjectNode t = elemento(ev, "titulo-verso", "Título do verso", "texto", 20, 16, w - 40, 10);
            t.putObject("props").put("texto", "Programação").put("fonte", "Inter").put("tamanho", 16)
                    .put("peso", 700).put("cor", "#111827").put("alinhamento", "centro").put("vertical", "meio");
            elemento(ev, "programacao", "Programação do evento", "programacao", 20, 32, w - 40, h - 52)
                    .putObject("props").put("fonte", "Inter").put("tamanho", 9.5).put("cor", "#111827")
                    .put("corCabecalho", "#1f2a44").put("corTextoCabecalho", "#ffffff").put("corLinhas", "#f3f4f6");
            avisos.add("O verso em HTML virou a tabela de programação do evento: confira no editor.");
        }
        return new Resultado(d, avisos);
    }

    private static ObjectNode elemento(ArrayNode els, String id, String nome, String tipo, double x, double y,
            double largura, double altura) {
        return els.addObject().put("id", id).put("nome", nome).put("tipo", tipo).put("x", r(x)).put("y", r(y))
                .put("largura", r(largura)).put("altura", r(altura));
    }

    private static void estilo(ObjectNode p, CampoPosicionado c) {
        boolean serif = c.fonte() == CampoPosicionado.Fonte.SERIF;
        p.put("fonte", serif ? "EB Garamond" : "Inter").put("tamanho", c.tamanho()).put("cor", cor(c.cor()))
                .put("alinhamento", switch (c.alinhamento() == null ? CampoPosicionado.Alinhamento.ESQUERDA
                        : c.alinhamento()) {
                    case ESQUERDA -> "esquerda";
                    case CENTRO -> "centro";
                    case DIREITA -> "direita";
                });
        if (c.negrito()) {
            p.put("peso", serif ? 600 : 700);
        }
        if (c.italico()) {
            p.put("italico", true);
        }
    }

    private static String cor(String c) {
        return c != null && c.matches("#[0-9a-fA-F]{6}") ? c.toLowerCase() : "#000000";
    }

    private static double mm(double pct, double total) {
        return Math.max(0, Math.min(total, pct / 100 * total));
    }

    private static double r(double v) {
        return Math.round(v * 100) / 100.0;
    }

    /** O texto do editor aceita &lt;b&gt;, &lt;i&gt;, &lt;u&gt; e &lt;br&gt;: o texto antigo era puro. */
    private static String escapar(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
