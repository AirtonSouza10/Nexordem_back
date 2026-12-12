package com.nexordem.certificado.design;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.LayerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.util.Matrix;
import org.springframework.stereotype.Component;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.nexordem.exceptions.NegocioException;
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
 * <li>resolve no backend tudo o que depende dos dados: variaveis dos textos (sem HTML: o render usa textContent),
 * elementos condicionais e QR codes (SVG vetorial);</li>
 * <li>desenha no Chromium com a mesma funcao do editor;</li>
 * <li>se alguma pagina tem fundo em PDF, coloca o PDF original por baixo como vetor (PDFBox).</li>
 * </ol>
 */
@Component
@RequiredArgsConstructor
public class RenderDesignCertificado {

    /** Busca um arquivo do sistema pelo id (o chamador ja conferiu a permissao e pode guardar em cache no lote). */
    public interface Arquivos extends Function<UUID, ChromiumCertificados.Recurso> {
    }

    private final ChromiumCertificados chromium;
    private final ObjectMapper json;

    /** Copia do design com variaveis, condicoes e QR codes resolvidos (o que o editor mostra na previa). */
    public ObjectNode resolver(JsonNode design, Map<String, String> valores) {
        ValidadorDesign.validar(design);
        ObjectNode d = (ObjectNode) design.deepCopy();
        for (JsonNode p : d.path("paginas")) {
            ArrayNode els = (ArrayNode) p.path("elementos");
            for (int i = els.size() - 1; i >= 0; i--) {
                ObjectNode e = (ObjectNode) els.get(i);
                String cond = e.path("condicao").asString("");
                if (e.path("oculto").asBoolean(false) || (!cond.isBlank() && vazio(valores.get(cond)))) {
                    els.remove(i);
                    continue;
                }
                ObjectNode props = (ObjectNode) e.path("props");
                switch (e.path("tipo").asString()) {
                    case "texto" -> props.put("texto", texto(props.path("texto").asString(""), valores));
                    case "qrcode" -> {
                        String conteudo = MotorVariaveis.texto(props.path("conteudo").asString(""), valores);
                        props.put("imagem", conteudo.isBlank() ? null
                                : qrSvg(conteudo, props.path("cor").asString("#000000")));
                    }
                    default -> {
                    }
                }
            }
        }
        return d;
    }

    /** PDF com os dados informados. */
    public byte[] pdf(JsonNode design, Map<String, String> valores, Arquivos arquivos) {
        ObjectNode d = resolver(design, valores);
        Map<String, ChromiumCertificados.Recurso> recursos = new HashMap<>();
        List<byte[]> fundosPdf = new ArrayList<>();
        for (JsonNode p : d.path("paginas")) {
            JsonNode f = p.path("fundo");
            byte[] fundoPdf = null;
            if ("pdf".equals(f.path("tipo").asString())) {
                ChromiumCertificados.Recurso r = carregar(f.path("arquivo").asString(), arquivos);
                if (!"application/pdf".equals(r.contentType())) {
                    throw new NegocioException("FUNDO_INVALIDO", "O fundo marcado como PDF não é um PDF.");
                }
                fundoPdf = r.conteudo();
            } else if ("imagem".equals(f.path("tipo").asString())) {
                String ref = f.path("arquivo").asString();
                recursos.put(ref, carregar(ref, arquivos));
            }
            fundosPdf.add(fundoPdf);
            for (JsonNode e : p.path("elementos")) {
                if ("imagem".equals(e.path("tipo").asString())) {
                    String ref = e.path("props").path("arquivo").asString();
                    recursos.put(ref, carregar(ref, arquivos));
                }
            }
        }
        double largura = d.path("pagina").path("largura").asDouble();
        double altura = d.path("pagina").path("altura").asDouble();
        byte[] pdf = chromium.pdf(json.writeValueAsString(d), largura, altura, recursos);
        return fundosPdf.stream().allMatch(b -> b == null) ? pdf : comFundos(pdf, fundosPdf);
    }

    private static ChromiumCertificados.Recurso carregar(String ref, Arquivos arquivos) {
        Matcher m = ValidadorDesign.ARQUIVO.matcher(ref);
        if (!m.matches()) {
            throw new NegocioException("DESIGN_INVALIDO", "Só são aceitos arquivos enviados ao sistema.");
        }
        ChromiumCertificados.Recurso r = arquivos.apply(UUID.fromString(m.group(1)));
        if (r == null) {
            throw new NegocioException("ARQUIVO_NAO_ENCONTRADO", "Uma imagem do certificado não foi encontrada.");
        }
        return r;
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

    /** Variaveis e secoes de um texto do certificado, mantendo as quebras de linha. */
    static String texto(String t, Map<String, String> valores) {
        String comSecoes = Condicoes.secoes(t, valores, Map.of());
        String[] linhas = comSecoes.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < linhas.length; i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(MotorVariaveis.texto(linhas[i], valores));
        }
        return sb.toString();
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
            return "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));
        } catch (WriterException e) {
            throw new NegocioException("QRCODE_INVALIDO", "Conteúdo inválido para QR code.");
        }
    }

    private static boolean vazio(String v) {
        return v == null || v.isBlank();
    }
}
