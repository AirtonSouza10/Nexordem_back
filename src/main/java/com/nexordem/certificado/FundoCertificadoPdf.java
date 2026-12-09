package com.nexordem.certificado;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.LayerUtility;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.util.Matrix;
import org.springframework.stereotype.Component;

import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.logotipo.LogotiposImpressao;
import com.nexordem.service.QrCodeService;

import lombok.RequiredArgsConstructor;

/**
 * Gera o certificado de um modelo com imagem de fundo (PNG/JPG ou PDF de uma pagina): o fundo ocupa a folha A4
 * inteira e os campos sao escritos por cima com PDFBox, nas posicoes salvas em %.
 * Fontes padrao do PDF (Times, Helvetica, Courier), que cobrem a acentuacao do portugues.
 */
@Component
@RequiredArgsConstructor
public class FundoCertificadoPdf {

    /** Fundo enviado. */
    public record Fundo(byte[] conteudo, String contentType) {
    }

    public record AssinaturaImagem(String nome, String cargo, byte[] imagem) {
    }

    /**
     * @param texto resolve as variaveis de um campo de texto (sem HTML)
     * @param urlValidacao conteudo do QR code
     * @param verso PDF ja pronto do verso (ou nulo)
     * @param logotipos logotipos da unidade (campos LOGOTIPO); nulo = campos de logotipo ficam vazios
     */
    public record Dados(OrientacaoCertificado orientacao, Fundo fundo, List<CampoPosicionado> campos,
            UnaryOperator<String> texto, String urlValidacao, List<AssinaturaImagem> assinaturas, byte[] verso,
            LogotiposImpressao.Conjunto logotipos) {
    }

    private static final float LINHA = 1.2f;

    private final QrCodeService qrCode;

    public byte[] gerar(Dados d) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDRectangle a4 = d.orientacao() == OrientacaoCertificado.RETRATO ? PDRectangle.A4
                    : new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
            PDPage pagina = new PDPage(a4);
            doc.addPage(pagina);
            PDDocument fundoPdf = null;
            try {
                try (PDPageContentStream cs = new PDPageContentStream(doc, pagina)) {
                    fundoPdf = desenharFundo(doc, cs, d.fundo(), a4);
                    for (CampoPosicionado c : d.campos()) {
                        switch (c.tipo()) {
                            case TEXTO -> texto(cs, c, d.texto().apply(c.conteudo() == null ? "" : c.conteudo()), a4);
                            case QRCODE -> qr(doc, cs, c, d.urlValidacao(), a4);
                            case ASSINATURAS -> assinaturas(doc, cs, c, d.assinaturas(), a4);
                            case LOGOTIPO -> logotipo(doc, cs, c, d.logotipos(), a4);
                        }
                    }
                }
                if (d.verso() != null) {
                    try (PDDocument verso = Loader.loadPDF(d.verso())) {
                        new PDFMergerUtility().appendDocument(doc, verso);
                    }
                }
                doc.save(out);
            } finally {
                if (fundoPdf != null) {
                    fundoPdf.close();
                }
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new NegocioException("CERTIFICADO_PDF", "Não foi possível gerar o PDF com este modelo: "
                    + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    /** O fundo PDF precisa ficar aberto ate salvar (devolvido para fechar depois). */
    private static PDDocument desenharFundo(PDDocument doc, PDPageContentStream cs, Fundo f, PDRectangle a4)
            throws IOException {
        if (f == null) {
            return null;
        }
        if ("application/pdf".equals(f.contentType())) {
            PDDocument origem = Loader.loadPDF(f.conteudo());
            if (origem.getNumberOfPages() == 0) {
                origem.close();
                throw new NegocioException("FUNDO_INVALIDO", "O PDF do fundo não tem páginas.");
            }
            PDFormXObject form = new LayerUtility(doc).importPageAsForm(origem, 0);
            PDRectangle caixa = form.getBBox();
            cs.saveGraphicsState();
            cs.transform(Matrix.getScaleInstance(a4.getWidth() / caixa.getWidth(), a4.getHeight() / caixa.getHeight()));
            cs.transform(Matrix.getTranslateInstance(-caixa.getLowerLeftX(), -caixa.getLowerLeftY()));
            cs.drawForm(form);
            cs.restoreGraphicsState();
            return origem;
        }
        PDImageXObject img = PDImageXObject.createFromByteArray(doc, f.conteudo(), "fundo");
        cs.drawImage(img, 0, 0, a4.getWidth(), a4.getHeight());
        return null;
    }

    private static void texto(PDPageContentStream cs, CampoPosicionado c, String conteudo, PDRectangle a4)
            throws IOException {
        PDType1Font fonte = fonte(c);
        float tam = (float) c.tamanho();
        float x = (float) (c.x() / 100 * a4.getWidth());
        float largura = (float) (c.largura() / 100 * a4.getWidth());
        float topo = a4.getHeight() - (float) (c.y() / 100 * a4.getHeight());
        List<String> linhas = quebrar(limpar(conteudo, fonte), fonte, tam, largura);
        cs.setNonStrokingColor(cor(c.cor()));
        float ascendente = fonte.getFontDescriptor().getAscent() / 1000 * tam;
        float y = topo - ascendente;
        for (String linha : linhas) {
            float lw = largura(fonte, linha, tam);
            float xi = switch (c.alinhamento() == null ? CampoPosicionado.Alinhamento.ESQUERDA : c.alinhamento()) {
                case ESQUERDA -> x;
                case CENTRO -> x + (largura - lw) / 2;
                case DIREITA -> x + largura - lw;
            };
            if (!linha.isEmpty()) {
                cs.beginText();
                cs.setFont(fonte, tam);
                cs.newLineAtOffset(xi, y);
                cs.showText(linha);
                cs.endText();
            }
            y -= tam * LINHA;
        }
    }

    private void qr(PDDocument doc, PDPageContentStream cs, CampoPosicionado c, String url, PDRectangle a4)
            throws IOException {
        float lado = (float) (c.largura() / 100 * a4.getWidth());
        float x = (float) (c.x() / 100 * a4.getWidth());
        float topo = a4.getHeight() - (float) (c.y() / 100 * a4.getHeight());
        PDImageXObject img = PDImageXObject.createFromByteArray(doc, qrCode.png(url, 600), "qrcode");
        cs.drawImage(img, x, topo - lado, lado, lado);
    }

    /**
     * Logotipo dentro da caixa, sem distorcer: cabe na largura e na altura, alinhado na horizontal conforme o campo e
     * centralizado na vertical. "evento.parceiros" divide a caixa entre os parceiros, lado a lado.
     */
    private static void logotipo(PDDocument doc, PDPageContentStream cs, CampoPosicionado c,
            LogotiposImpressao.Conjunto logos, PDRectangle a4) throws IOException {
        if (logos == null) {
            return;
        }
        List<LogotiposImpressao.Imagem> imagens = LogotiposImpressao.EVENTO_PARCEIROS.equals(c.conteudo())
                ? logos.listaParceiros()
                : java.util.Optional.ofNullable(logos.porChave(c.conteudo())).map(List::of).orElse(List.of());
        if (imagens.isEmpty()) {
            return;
        }
        float x0 = (float) (c.x() / 100 * a4.getWidth());
        float larguraTotal = (float) (c.largura() / 100 * a4.getWidth());
        float altura = (float) (c.altura() / 100 * a4.getHeight());
        float topo = a4.getHeight() - (float) (c.y() / 100 * a4.getHeight());
        if (altura <= 0) {
            return;
        }
        // entre parceiros, 6% da caixa de respiro
        float espaco = imagens.size() > 1 ? larguraTotal * 0.06f / (imagens.size() - 1) : 0;
        float coluna = (larguraTotal - espaco * (imagens.size() - 1)) / imagens.size();
        float[] larguras = new float[imagens.size()];
        float[] alturas = new float[imagens.size()];
        float ocupado = 0;
        for (int i = 0; i < imagens.size(); i++) {
            LogotiposImpressao.Imagem img = imagens.get(i);
            float escala = Math.min(coluna / img.largura(), altura / img.altura());
            larguras[i] = img.largura() * escala;
            alturas[i] = img.altura() * escala;
            ocupado += larguras[i];
        }
        ocupado += espaco * (imagens.size() - 1);
        float x = switch (c.alinhamento() == null ? CampoPosicionado.Alinhamento.CENTRO : c.alinhamento()) {
            case ESQUERDA -> x0;
            case CENTRO -> x0 + (larguraTotal - ocupado) / 2;
            case DIREITA -> x0 + larguraTotal - ocupado;
        };
        for (int i = 0; i < imagens.size(); i++) {
            PDImageXObject img = PDImageXObject.createFromByteArray(doc, imagens.get(i).png(), "logotipo" + i);
            cs.drawImage(img, x, topo - altura + (altura - alturas[i]) / 2, larguras[i], alturas[i]);
            x += larguras[i] + espaco;
        }
    }

    /** As assinaturas lado a lado dentro da caixa: imagem, linha, nome e cargo. */
    private static void assinaturas(PDDocument doc, PDPageContentStream cs, CampoPosicionado c,
            List<AssinaturaImagem> lista, PDRectangle a4) throws IOException {
        if (lista.isEmpty()) {
            return;
        }
        float x0 = (float) (c.x() / 100 * a4.getWidth());
        float larguraTotal = (float) (c.largura() / 100 * a4.getWidth());
        float altura = (float) (c.altura() / 100 * a4.getHeight());
        float topo = a4.getHeight() - (float) (c.y() / 100 * a4.getHeight());
        float coluna = larguraTotal / lista.size();
        float tam = (float) c.tamanho();
        PDType1Font fonteNome = fonte(c.fonte(), true, c.italico());
        PDType1Font fonteCargo = fonte(c.fonte(), false, c.italico());
        Color cor = cor(c.cor());
        // espaco do texto (nome + cargo) embaixo; o resto e da imagem
        float texto = tam * LINHA * 2 + 4;
        float alturaImagem = Math.max(0, altura - texto - 4);
        for (int i = 0; i < lista.size(); i++) {
            AssinaturaImagem a = lista.get(i);
            float cx = x0 + coluna * i;
            float linhaY = topo - alturaImagem - 2;
            if (a.imagem() != null && alturaImagem > 0) {
                try {
                    PDImageXObject img = PDImageXObject.createFromByteArray(doc, a.imagem(), "assinatura" + i);
                    float escala = Math.min((coluna * 0.8f) / img.getWidth(), alturaImagem / img.getHeight());
                    float w = img.getWidth() * escala;
                    float h = img.getHeight() * escala;
                    cs.drawImage(img, cx + (coluna - w) / 2, linhaY + 1, w, h);
                } catch (IOException | IllegalArgumentException e) {
                    // imagem que o PDFBox nao le (ex.: WebP): fica so a linha
                }
            }
            cs.setStrokingColor(cor);
            cs.setLineWidth(0.6f);
            cs.moveTo(cx + coluna * 0.1f, linhaY);
            cs.lineTo(cx + coluna * 0.9f, linhaY);
            cs.stroke();
            cs.setNonStrokingColor(cor);
            centralizado(cs, fonteNome, tam, limpar(a.nome(), fonteNome), cx, coluna, linhaY - 3 - tam * 0.8f);
            if (a.cargo() != null && !a.cargo().isBlank()) {
                centralizado(cs, fonteCargo, tam * 0.85f, limpar(a.cargo(), fonteCargo), cx, coluna,
                        linhaY - 3 - tam * 0.8f - tam * LINHA);
            }
        }
    }

    private static void centralizado(PDPageContentStream cs, PDType1Font f, float tam, String s, float x,
            float largura, float y) throws IOException {
        String t = quebrar(s, f, tam, largura).stream().findFirst().orElse("");
        cs.beginText();
        cs.setFont(f, tam);
        cs.newLineAtOffset(x + (largura - largura(f, t, tam)) / 2, y);
        cs.showText(t);
        cs.endText();
    }

    /** Quebra cada paragrafo em linhas que cabem na largura. */
    static List<String> quebrar(String texto, PDType1Font f, float tam, float largura) throws IOException {
        List<String> linhas = new ArrayList<>();
        for (String paragrafo : texto.replace("\r\n", "\n").split("\n", -1)) {
            StringBuilder atual = new StringBuilder();
            for (String palavra : paragrafo.trim().split("\\s+")) {
                if (palavra.isEmpty()) {
                    continue;
                }
                String tentativa = atual.isEmpty() ? palavra : atual + " " + palavra;
                if (largura(f, tentativa, tam) <= largura || atual.isEmpty()) {
                    atual.setLength(0);
                    atual.append(tentativa);
                } else {
                    linhas.add(atual.toString());
                    atual.setLength(0);
                    atual.append(palavra);
                }
            }
            linhas.add(atual.toString());
        }
        return linhas;
    }

    private static float largura(PDType1Font f, String s, float tam) throws IOException {
        return f.getStringWidth(s) / 1000 * tam;
    }

    /** Troca o que a fonte padrao nao tem (emoji, alguns simbolos) por equivalentes ou espaco. */
    static String limpar(String s, PDType1Font f) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        s.codePoints().forEach(cp -> {
            String ch = new String(Character.toChars(cp));
            if (cp == '\n' || codificavel(f, ch)) {
                sb.append(ch);
            } else if (cp == '\t' || Character.isWhitespace(cp)) {
                sb.append(' ');
            } else {
                sb.append(switch (cp) {
                    case 0x2010, 0x2011, 0x2012 -> "-";
                    default -> "";
                });
            }
        });
        return sb.toString();
    }

    private static boolean codificavel(PDType1Font f, String ch) {
        try {
            f.encode(ch);
            return true;
        } catch (IllegalArgumentException | IOException e) {
            return false;
        }
    }

    private static PDType1Font fonte(CampoPosicionado c) {
        return fonte(c.fonte(), c.negrito(), c.italico());
    }

    static PDType1Font fonte(CampoPosicionado.Fonte f, boolean negrito, boolean italico) {
        FontName nome = switch (f == null ? CampoPosicionado.Fonte.SERIF : f) {
            case SERIF -> negrito ? (italico ? FontName.TIMES_BOLD_ITALIC : FontName.TIMES_BOLD)
                    : (italico ? FontName.TIMES_ITALIC : FontName.TIMES_ROMAN);
            case SANS -> negrito ? (italico ? FontName.HELVETICA_BOLD_OBLIQUE : FontName.HELVETICA_BOLD)
                    : (italico ? FontName.HELVETICA_OBLIQUE : FontName.HELVETICA);
            case MONO -> negrito ? (italico ? FontName.COURIER_BOLD_OBLIQUE : FontName.COURIER_BOLD)
                    : (italico ? FontName.COURIER_OBLIQUE : FontName.COURIER);
        };
        return new PDType1Font(nome);
    }

    static Color cor(String hex) {
        if (hex == null || !hex.matches("#[0-9a-fA-F]{6}")) {
            return Color.BLACK;
        }
        return new Color(Integer.parseInt(hex.substring(1), 16));
    }
}
