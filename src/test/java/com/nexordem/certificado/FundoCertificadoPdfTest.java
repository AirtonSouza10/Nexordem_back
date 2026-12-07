package com.nexordem.certificado;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import com.nexordem.certificado.CampoPosicionado.Alinhamento;
import com.nexordem.certificado.CampoPosicionado.Fonte;
import com.nexordem.certificado.CampoPosicionado.Tipo;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.service.QrCodeService;

/** Modelo com fundo enviado: texto por cima do fundo (imagem ou PDF), com acentos, quebra de linha e QR code. */
class FundoCertificadoPdfTest {

    private final FundoCertificadoPdf gerador = new FundoCertificadoPdf(new QrCodeService());
    private final TemplateCertificado template = new TemplateCertificado();

    private static final Map<String, String> VALORES = Map.of("participante.nome", "José Antônio da Conceição",
            "evento.titulo", "Seminário “Direito & Tecnologia”", "certificado.cargaHoraria", "8 horas",
            "certificado.codigo", "8F2K-91QX-7TZ3");

    private List<CampoPosicionado> campos() {
        return List.of(
                new CampoPosicionado(Tipo.TEXTO, "CERTIFICADO", 10, 12, 80, 0, Fonte.SERIF, 40, "#1a3a6b",
                        Alinhamento.CENTRO, true, false),
                new CampoPosicionado(Tipo.TEXTO, "{{participante.nome}}", 10, 35, 80, 0, Fonte.SERIF, 28, "#000000",
                        Alinhamento.CENTRO, true, true),
                new CampoPosicionado(Tipo.TEXTO,
                        "participou do {{evento.titulo}}, com carga horária de {{certificado.cargaHoraria}}, "
                                + "realizado na Subseção de Ceilândia. Texto longo para quebrar em várias linhas.",
                        15, 48, 70, 0, Fonte.SANS, 14, "#333333", Alinhamento.CENTRO, false, false),
                new CampoPosicionado(Tipo.QRCODE, null, 85, 78, 10, 0, null, 0, null, null, false, false),
                new CampoPosicionado(Tipo.TEXTO, "Código {{certificado.codigo}}", 60, 92, 34, 0, Fonte.MONO, 9,
                        "#555555", Alinhamento.DIREITA, false, false),
                new CampoPosicionado(Tipo.ASSINATURAS, null, 15, 68, 60, 22, Fonte.SERIF, 11, "#000000", null,
                        false, false));
    }

    @Test
    void escreveSobreFundoDeImagem() throws Exception {
        byte[] pdf = gerar(new FundoCertificadoPdf.Fundo(png(), "image/png"), "imagem");
        try (var doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isEqualTo(1);
            assertThat(doc.getPage(0).getMediaBox().getWidth()).isGreaterThan(doc.getPage(0).getMediaBox().getHeight());
            String t = new PDFTextStripper().getText(doc);
            assertThat(t).contains("José Antônio da Conceição").contains("“Direito & Tecnologia”")
                    .contains("8F2K-91QX-7TZ3").contains("Dra. Ana Ribeiro").contains("Presidente");
        }
    }

    @Test
    void escreveSobreFundoPdfEJuntaOVerso() throws Exception {
        byte[] verso = pdfFundo();
        byte[] pdf = gerador.gerar(new FundoCertificadoPdf.Dados(OrientacaoCertificado.PAISAGEM,
                new FundoCertificadoPdf.Fundo(pdfFundo(), "application/pdf"), campos(),
                t -> template.puro(t, VALORES), "https://exemplo/validar/8F2K-91QX-7TZ3", assinaturas(), verso));
        salvar(pdf, "pdf");
        try (var doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isEqualTo(2);
            String frente = new PDFTextStripper() {
                {
                    setEndPage(1);
                }
            }.getText(doc);
            assertThat(frente).contains("FUNDO EM PDF").contains("José Antônio da Conceição");
        }
    }

    @Test
    void quebraLinhasPelaLargura() throws Exception {
        PDType1Font f = new PDType1Font(FontName.HELVETICA);
        List<String> linhas = FundoCertificadoPdf.quebrar("um dois três quatro cinco seis\nsete", f, 12, 60);
        assertThat(linhas.size()).isGreaterThan(2);
        assertThat(linhas.getLast()).isEqualTo("sete");
        assertThat(FundoCertificadoPdf.limpar("a😀b\tc", f)).isEqualTo("ab c");
    }

    private byte[] gerar(FundoCertificadoPdf.Fundo fundo, String nome) throws Exception {
        byte[] pdf = gerador.gerar(new FundoCertificadoPdf.Dados(OrientacaoCertificado.PAISAGEM, fundo, campos(),
                t -> template.puro(t, VALORES), "https://exemplo/validar/8F2K-91QX-7TZ3", assinaturas(), null));
        salvar(pdf, nome);
        return pdf;
    }

    private static List<FundoCertificadoPdf.AssinaturaImagem> assinaturas() throws Exception {
        BufferedImage img = new BufferedImage(300, 100, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(20, 40, 120));
        g.setStroke(new BasicStroke(4));
        g.drawPolyline(new int[] { 10, 60, 100, 160, 220, 290 }, new int[] { 70, 20, 80, 30, 75, 40 }, 6);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return List.of(new FundoCertificadoPdf.AssinaturaImagem("Dra. Ana Ribeiro", "Presidente da Subseção",
                out.toByteArray()), new FundoCertificadoPdf.AssinaturaImagem("Dr. Carlos Lima", "Presidente da Comissão",
                        null));
    }

    private static byte[] png() throws Exception {
        BufferedImage img = new BufferedImage(1754, 1240, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(250, 246, 235));
        g.fillRect(0, 0, 1754, 1240);
        g.setColor(new Color(180, 140, 60));
        g.setStroke(new BasicStroke(30));
        g.drawRect(40, 40, 1674, 1160);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static byte[] pdfFundo() throws Exception {
        try (PDDocument d = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage p = new PDPage(new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()));
            d.addPage(p);
            try (PDPageContentStream cs = new PDPageContentStream(d, p)) {
                cs.setStrokingColor(new Color(30, 60, 110));
                cs.setLineWidth(12);
                cs.addRect(20, 20, p.getMediaBox().getWidth() - 40, p.getMediaBox().getHeight() - 40);
                cs.stroke();
                cs.beginText();
                cs.setFont(new PDType1Font(FontName.HELVETICA), 10);
                cs.newLineAtOffset(40, 40);
                cs.showText("FUNDO EM PDF");
                cs.endText();
            }
            d.save(out);
            return out.toByteArray();
        }
    }

    private static void salvar(byte[] pdf, String nome) throws Exception {
        Path dir = Path.of("target/amostras-certificado");
        Files.createDirectories(dir);
        Files.write(dir.resolve("fundo-" + nome + ".pdf"), pdf);
        try (var doc = Loader.loadPDF(pdf)) {
            ImageIO.write(new PDFRenderer(doc).renderImageWithDPI(0, 70), "png",
                    new File(dir.toFile(), "fundo-" + nome + ".png"));
        }
    }
}
