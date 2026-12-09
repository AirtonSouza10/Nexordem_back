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
import com.nexordem.enumerator.VarianteLogotipo;
import com.nexordem.logotipo.LogotiposImpressao;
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
                t -> template.puro(t, VALORES), "https://exemplo/validar/8F2K-91QX-7TZ3", assinaturas(), verso, null));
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
    void campoLogotipoCabeNaCaixaSemDistorcer() throws Exception {
        LogotiposImpressao.Imagem logo = imagem(400, 100, "Logo da unidade", true);
        LogotiposImpressao.Imagem parceiro = imagem(200, 200, "Parceiro", true);
        var conjunto = new LogotiposImpressao.Conjunto("Ceilândia",
                java.util.Map.of(VarianteLogotipo.PRINCIPAL, logo), java.util.Map.of(9L, parceiro, 10L, parceiro),
                imagem(300, 84, "Nexordem", false));
        List<CampoPosicionado> campos = List.of(
                logotipo("unidade.logo", 10, 5, 30, 20, CampoPosicionado.Alinhamento.ESQUERDA),
                logotipo("evento.parceiros", 50, 80, 40, 10, CampoPosicionado.Alinhamento.DIREITA),
                logotipo("sistema.logo", 80, 5, 10, 5, null),
                // variante que nao existe no conjunto: fica vazio, sem erro
                logotipo("unidade.simbolo", 5, 50, 10, 10, null));
        byte[] pdf = gerador.gerar(new FundoCertificadoPdf.Dados(OrientacaoCertificado.PAISAGEM, null, campos,
                t -> template.puro(t, VALORES), "https://x", List.of(), null, conjunto));
        salvar(pdf, "logotipos");
        try (var doc = Loader.loadPDF(pdf)) {
            var desenhos = new java.util.ArrayList<float[]>();
            new org.apache.pdfbox.contentstream.PDFStreamEngine() {
                {
                    addOperator(new org.apache.pdfbox.contentstream.operator.state.Concatenate(this));
                    addOperator(new org.apache.pdfbox.contentstream.operator.state.Save(this));
                    addOperator(new org.apache.pdfbox.contentstream.operator.state.Restore(this));
                    addOperator(new org.apache.pdfbox.contentstream.operator.DrawObject(this));
                }

                @Override
                protected void processOperator(org.apache.pdfbox.contentstream.operator.Operator op,
                        List<org.apache.pdfbox.cos.COSBase> args) throws java.io.IOException {
                    if ("Do".equals(op.getName())) {
                        var m = getGraphicsState().getCurrentTransformationMatrix();
                        desenhos.add(new float[] { m.getTranslateX(), m.getTranslateY(), m.getScalingFactorX(),
                                m.getScalingFactorY() });
                    }
                    super.processOperator(op, args);
                }
            }.processPage(doc.getPage(0));
            // logo da unidade + 2 parceiros + Nexordem
            assertThat(desenhos).hasSize(4);
            float paginaL = doc.getPage(0).getMediaBox().getWidth();
            float[] unidade = desenhos.getFirst();
            // caixa 30% x 20%: o logo 4:1 ocupa a largura toda e mantem a proporcao
            assertThat(unidade[2]).isCloseTo(paginaL * 0.30f, org.assertj.core.data.Offset.offset(0.5f));
            assertThat(unidade[2] / unidade[3]).isCloseTo(4f, org.assertj.core.data.Offset.offset(0.01f));
            assertThat(unidade[0]).isCloseTo(paginaL * 0.10f, org.assertj.core.data.Offset.offset(0.5f));
            // parceiros quadrados, alinhados a direita da caixa
            float[] ultimo = desenhos.get(2);
            assertThat(ultimo[2]).isCloseTo(ultimo[3], org.assertj.core.data.Offset.offset(0.01f));
            assertThat(ultimo[0] + ultimo[2]).isCloseTo(paginaL * 0.90f, org.assertj.core.data.Offset.offset(0.5f));
        }
    }

    private static CampoPosicionado logotipo(String chave, double x, double y, double largura, double altura,
            CampoPosicionado.Alinhamento alinhamento) {
        return new CampoPosicionado(CampoPosicionado.Tipo.LOGOTIPO, chave, x, y, largura, altura, null, 0, null,
                alinhamento, false, false);
    }

    private static LogotiposImpressao.Imagem imagem(int w, int h, String nome, boolean doCliente) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(java.awt.Color.decode("#0B1B3F"));
        g.fillRect(0, 0, w, h);
        g.dispose();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(img, "png", out);
        return new LogotiposImpressao.Imagem(out.toByteArray(), w, h, nome, doCliente);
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
                t -> template.puro(t, VALORES), "https://exemplo/validar/8F2K-91QX-7TZ3", assinaturas(), null, null));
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
