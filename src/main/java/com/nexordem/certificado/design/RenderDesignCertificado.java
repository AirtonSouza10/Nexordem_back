package com.nexordem.certificado.design;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.LayerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.util.Matrix;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.logotipo.LogotiposImpressao;
import com.nexordem.variaveis.Condicoes;
import com.nexordem.variaveis.MotorVariaveis;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Gera o PDF de um certificado do editor visual:
 * <ol>
 * <li>valida o design;</li>
 * <li>resolve no backend tudo o que depende dos dados: variaveis dos textos (escapadas; so &lt;b&gt;, &lt;i&gt;,
 * &lt;u&gt; e &lt;br&gt; passam), regras "exibir so se", assinaturas, logotipos, programacao, fontes enviadas e QR
 * codes (SVG vetorial);</li>
 * <li>desenha no Chromium com a mesma funcao do editor (os arquivos vem pelas referencias, ver {@link #recurso});</li>
 * <li>se alguma pagina tem fundo em PDF, coloca o PDF original por baixo como vetor (PDFBox).</li>
 * </ol>
 */
@Component
@RequiredArgsConstructor
public class RenderDesignCertificado {

    private static final Safelist MARCAS = Safelist.none().addTags("b", "strong", "i", "em", "u", "br");
    private static final Document.OutputSettings SAIDA = new Document.OutputSettings().prettyPrint(false);

    private final ChromiumCertificados chromium;
    private final ObjectMapper json;

    /** Copia do design pronta para desenhar com estes dados (o editor mostra exatamente isto na previa). */
    public ObjectNode resolver(JsonNode design, DadosDesign dados) {
        ValidadorDesign.validar(design, dados.familiasEnviadas());
        ObjectNode d = (ObjectNode) design.deepCopy();
        Map<String, String> v = dados.valores();
        java.util.Set<String> familias = new java.util.HashSet<>();
        for (JsonNode p : d.path("paginas")) {
            ArrayNode els = (ArrayNode) p.path("elementos");
            for (int i = els.size() - 1; i >= 0; i--) {
                ObjectNode e = (ObjectNode) els.get(i);
                if (e.path("oculto").asBoolean(false) || !visivel(e, v) || !preencher(e, dados)) {
                    els.remove(i);
                    continue;
                }
                String fonte = e.path("props").path("fonte").asString("");
                if (!fonte.isBlank()) {
                    familias.add(fonte);
                }
            }
        }
        d.remove("fontes");
        ArrayNode fontes = d.putArray("fontes");
        Map<String, List<DadosDesign.Fonte>> porFamilia = new LinkedHashMap<>();
        dados.fontes().stream().filter(f -> familias.contains(f.familia()))
                .forEach(f -> porFamilia.computeIfAbsent(f.familia(), k -> new ArrayList<>()).add(f));
        porFamilia.forEach((familia, arquivos) -> {
            ObjectNode f = fontes.addObject().put("familia", familia).put("generica", "sans-serif");
            ArrayNode a = f.putArray("arquivos");
            arquivos.forEach(x -> a.addObject().put("arquivo", "fonte:" + x.id()).put("peso", String.valueOf(x.peso()))
                    .put("estilo", x.estilo()));
        });
        return d;
    }

    /** Regra "exibir so se" (e a forma curta `condicao`). */
    static boolean visivel(JsonNode e, Map<String, String> v) {
        String cond = e.path("condicao").asString("");
        if (!cond.isBlank() && vazio(v.get(cond))) {
            return false;
        }
        JsonNode r = e.path("regra");
        if (!r.isObject()) {
            return true;
        }
        String valor = v.getOrDefault(r.path("variavel").asString(""), "").trim();
        String esperado = r.path("valor").asString("").trim();
        return switch (r.path("operador").asString("preenchido")) {
            case "vazio" -> valor.isEmpty();
            case "igual" -> valor.equalsIgnoreCase(esperado);
            case "diferente" -> !valor.equalsIgnoreCase(esperado);
            case "contem" -> valor.toLowerCase(Locale.ROOT).contains(esperado.toLowerCase(Locale.ROOT));
            default -> !valor.isEmpty();
        };
    }

    /** Preenche o elemento com os dados; false = o elemento sai (ex.: assinatura que o evento nao tem). */
    private static boolean preencher(ObjectNode e, DadosDesign dados) {
        ObjectNode props = (ObjectNode) e.path("props");
        Map<String, String> v = dados.valores();
        switch (e.path("tipo").asString()) {
            case "texto" -> props.put("texto", texto(props.path("texto").asString(""), v));
            case "qrcode" -> {
                String conteudo = MotorVariaveis.texto(props.path("conteudo").asString(""), v);
                if (conteudo.isBlank()) {
                    return false;
                }
                props.put("imagem", qrSvg(conteudo, props.path("cor").asString("#000000")));
            }
            case "assinatura" -> {
                int n = props.path("indice").asInt(1);
                if (n < 1 || n > dados.assinaturas().size()) {
                    return false;
                }
                DadosDesign.Assinatura a = dados.assinaturas().get(n - 1);
                props.put("nome", a.nome());
                props.put("cargo", a.cargo() == null ? "" : a.cargo());
                if (a.imagem() != null) {
                    props.put("imagem", "assinatura:" + n);
                } else {
                    props.remove("imagem");
                }
            }
            case "assinaturas" -> {
                if (dados.assinaturas().isEmpty()) {
                    return false;
                }
                ArrayNode itens = props.putArray("itens");
                for (int i = 0; i < dados.assinaturas().size(); i++) {
                    DadosDesign.Assinatura a = dados.assinaturas().get(i);
                    ObjectNode it = itens.addObject().put("nome", a.nome()).put("cargo",
                            a.cargo() == null ? "" : a.cargo());
                    if (a.imagem() != null) {
                        it.put("imagem", "assinatura:" + (i + 1));
                    }
                }
            }
            case "logotipo" -> {
                LogotiposImpressao.Conjunto logos = dados.logotipos();
                String chave = props.path("chave").asString("");
                if (logos == null) {
                    return false;
                }
                if (LogotiposImpressao.EVENTO_PARCEIROS.equals(chave)) {
                    if (logos.parceiros().isEmpty()) {
                        return false;
                    }
                    ArrayNode itens = props.putArray("itens");
                    logos.parceiros().keySet().forEach(id -> itens.add("logotipo:" + LogotiposImpressao.PREFIXO_PARCEIRO + id));
                } else if (logos.porChave(chave) == null) {
                    return false;
                }
            }
            case "programacao" -> {
                ArrayNode linhas = props.putArray("linhas");
                for (String[] l : dados.programacao()) {
                    ArrayNode a = linhas.addArray();
                    for (int i = 0; i < 3; i++) {
                        a.add(i < l.length && l[i] != null ? l[i] : "");
                    }
                }
            }
            default -> {
            }
        }
        return true;
    }

    /** PDF com os dados informados. */
    public byte[] pdf(JsonNode design, DadosDesign dados) {
        ObjectNode d = resolver(design, dados);
        List<byte[]> fundosPdf = new ArrayList<>();
        for (JsonNode p : d.path("paginas")) {
            JsonNode f = p.path("fundo");
            byte[] fundoPdf = null;
            if ("pdf".equals(f.path("tipo").asString())) {
                ChromiumCertificados.Recurso r = recurso(f.path("arquivo").asString(), dados);
                if (r == null || !"application/pdf".equals(r.contentType())) {
                    throw new NegocioException("FUNDO_INVALIDO", "O fundo em PDF não foi encontrado.");
                }
                fundoPdf = r.conteudo();
            }
            fundosPdf.add(fundoPdf);
        }
        double largura = d.path("pagina").path("largura").asDouble();
        double altura = d.path("pagina").path("altura").asDouble();
        byte[] pdf = chromium.pdf(json.writeValueAsString(d), largura, altura, ref -> recurso(ref, dados));
        return fundosPdf.stream().allMatch(b -> b == null) ? pdf : comFundos(pdf, fundosPdf);
    }

    /** Primeira pagina como aparece no editor (PNG a 96 dpi), para conferir a fidelidade com o PDF. */
    public byte[] png(JsonNode design, DadosDesign dados) {
        ObjectNode d = resolver(design, dados);
        return chromium.png(json.writeValueAsString(d), d.path("pagina").path("largura").asDouble(),
                d.path("pagina").path("altura").asDouble(), ref -> recurso(ref, dados));
    }

    /**
     * Arquivo de uma referencia do design: "arquivo:uuid", "logotipo:chave", "moldura:chave:orientacao:cor",
     * "assinatura:n" ou "fonte:id". Nulo se nao existir (a imagem so fica de fora).
     */
    public static ChromiumCertificados.Recurso recurso(String ref, DadosDesign dados) {
        if (ref == null) {
            return null;
        }
        Matcher m = ValidadorDesign.ARQUIVO.matcher(ref);
        if (m.matches()) {
            return dados.arquivos().apply(UUID.fromString(m.group(1)));
        }
        if (ref.startsWith("logotipo:")) {
            LogotiposImpressao.Imagem img = dados.logotipos() == null ? null
                    : dados.logotipos().porChave(ref.substring("logotipo:".length()));
            return img == null ? null : new ChromiumCertificados.Recurso("image/png", img.png());
        }
        if (ref.startsWith("moldura:")) {
            String svg = Molduras.svgDaReferencia(ref);
            return svg == null ? null
                    : new ChromiumCertificados.Recurso("image/svg+xml", svg.getBytes(StandardCharsets.UTF_8));
        }
        if (ref.startsWith("assinatura:")) {
            try {
                int n = Integer.parseInt(ref.substring("assinatura:".length()));
                return n >= 1 && n <= dados.assinaturas().size() ? dados.assinaturas().get(n - 1).imagem() : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (ref.startsWith("fonte:")) {
            String id = ref.substring("fonte:".length());
            return dados.fontes().stream().filter(f -> String.valueOf(f.id()).equals(id)).findFirst()
                    .map(f -> f.arquivo().get()).orElse(null);
        }
        return null;
    }

    /** Fundo em PDF por baixo de cada pagina do Chromium; os dois entram como vetor (form XObject). */
    static byte[] comFundos(byte[] pdfChromium, List<byte[]> fundos) {
        try (PDDocument saida = new PDDocument(); PDDocument frente = Loader.loadPDF(pdfChromium);
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            LayerUtility camadas = new LayerUtility(saida);
            List<PDDocument> abertos = new ArrayList<>();
            try {
                for (int i = 0; i < frente.getNumberOfPages(); i++) {
                    PDRectangle caixa = frente.getPage(i).getMediaBox();
                    PDPage pagina = new PDPage(new PDRectangle(caixa.getWidth(), caixa.getHeight()));
                    saida.addPage(pagina);
                    try (PDPageContentStream cs = new PDPageContentStream(saida, pagina)) {
                        byte[] fundo = i < fundos.size() ? fundos.get(i) : null;
                        if (fundo != null) {
                            PDDocument f = Loader.loadPDF(fundo);
                            abertos.add(f);
                            desenhar(cs, camadas.importPageAsForm(f, 0), caixa);
                        }
                        desenhar(cs, camadas.importPageAsForm(frente, i), caixa);
                    }
                }
                saida.save(out);
            } finally {
                for (PDDocument f : abertos) {
                    f.close();
                }
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void desenhar(PDPageContentStream cs, PDFormXObject form, PDRectangle pagina) throws IOException {
        PDRectangle b = form.getBBox();
        cs.saveGraphicsState();
        cs.transform(Matrix.getScaleInstance(pagina.getWidth() / b.getWidth(), pagina.getHeight() / b.getHeight()));
        cs.transform(Matrix.getTranslateInstance(-b.getLowerLeftX(), -b.getLowerLeftY()));
        cs.drawForm(form);
        cs.restoreGraphicsState();
    }

    /**
     * Texto do certificado: secoes, variaveis escapadas e so a marcacao simples (&lt;b&gt;, &lt;i&gt;, &lt;u&gt;,
     * &lt;br&gt;). As quebras de linha (\n) continuam.
     */
    static String texto(String t, Map<String, String> valores) {
        String comSecoes = Condicoes.secoes(t, valores, Map.of());
        String preenchido = MotorVariaveis.html(comSecoes, valores, Map.of());
        return Jsoup.clean(preenchido, "", MARCAS, SAIDA);
    }

    /** QR code em SVG (vetor: nitido em qualquer tamanho), como data URI. */
    static String qrSvg(String conteudo, String cor) {
        try {
            BitMatrix m = new QRCodeWriter().encode(conteudo, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 0,
                            EncodeHintType.CHARACTER_SET, "UTF-8"));
            int n = m.getWidth();
            StringBuilder path = new StringBuilder();
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    if (m.get(x, y)) {
                        int ini = x;
                        while (x + 1 < n && m.get(x + 1, y)) {
                            x++;
                        }
                        path.append('M').append(ini).append(' ').append(y).append('h').append(x - ini + 1)
                                .append("v1h-").append(x - ini + 1).append('z');
                    }
                }
            }
            String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + n + " " + n
                    + "\" shape-rendering=\"crispEdges\"><path fill=\"" + cor + "\" d=\"" + path + "\"/></svg>";
            return "data:image/svg+xml;base64,"
                    + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));
        } catch (WriterException e) {
            throw new NegocioException("QRCODE_INVALIDO", "Conteúdo inválido para QR code.");
        }
    }

    private static boolean vazio(String v) {
        return v == null || v.isBlank();
    }
}
