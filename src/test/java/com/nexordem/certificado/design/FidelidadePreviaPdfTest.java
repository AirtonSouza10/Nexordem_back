package com.nexordem.certificado.design;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Fidelidade editor x PDF: o desenho na tela (o mesmo que o editor e a previa mostram) e o PDF impresso pelo
 * Chromium, rasterizado pelo PDFBox, precisam sair praticamente iguais em cada modelo de fabrica, com nome comum
 * e com nome longo (ajuste automatico). As imagens de diferenca ficam em target/fidelidade-certificado.
 */
class FidelidadePreviaPdfTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TemplatesCertificadoFabrica FABRICA = new TemplatesCertificadoFabrica(null, null, JSON);
    private static final Path SAIDA = Path.of("target/fidelidade-certificado");
    private static ChromiumCertificados chromium;
    private static RenderDesignCertificado render;

    @BeforeAll
    static void abrir() throws Exception {
        chromium = new ChromiumCertificados("", 1);
        render = new RenderDesignCertificado(chromium, JSON);
        Files.createDirectories(SAIDA);
    }

    @AfterAll
    static void fechar() {
        chromium.fechar();
    }

    @Test
    void cadaModeloDeFabricaSaiNoPdfIgualAoQueOEditorMostra() throws Exception {
        assumeTrue(chromium.disponivel(), "sem Chromium");
        String[][] pessoas = { { "comum", "Joana D'Ávila Conceição" },
                { "longo", "Maria Aparecida dos Santos Vasconcelos de Albuquerque Cavalcanti Figueiredo" } };
        StringBuilder relatorio = new StringBuilder();
        for (var d : FABRICA.definicoes()) {
            for (String[] p : pessoas) {
                Comparacao c = comparar(FABRICA.design(d.chave()), p[1], d.chave() + "-" + p[0]);
                relatorio.append(String.format(java.util.Locale.ROOT, "%-24s %-6s similaridade %.4f, pixels muito diferentes %.3f%%%n",
                        d.chave(), p[0], c.similaridade(), c.pixelsDiferentes() * 100));
                assertThat(c.similaridade()).as(d.chave() + " " + p[0]).isGreaterThan(0.985);
                assertThat(c.pixelsDiferentes()).as(d.chave() + " " + p[0] + " pixels muito diferentes")
                        .isLessThan(0.01);
            }
        }
        Files.writeString(SAIDA.resolve("relatorio.txt"), relatorio);
    }

    @Test
    void exemploComAcentosFundoEAssinaturasTambemBate() throws Exception {
        assumeTrue(chromium.disponivel(), "sem Chromium");
        Comparacao c = comparar(RenderDesignCertificadoTest.exemplo(), "Ângela Muñoz Ção-Ü", "exemplo-classico");
        assertThat(c.similaridade()).isGreaterThan(0.985);
        assertThat(c.pixelsDiferentes()).isLessThan(0.01);
    }

    @Test
    void termoDePosseComNomeEComissaoLongosTambemBate() throws Exception {
        assumeTrue(chromium.disponivel(), "sem Chromium");
        java.util.Map<String, String> extras = java.util.Map.of("posse.comissao",
                "Comissão de Defesa dos Direitos da Pessoa com Deficiência, da Pessoa Idosa e das Minorias Sociais");
        Comparacao c = comparar(FABRICA.design("termo-posse"),
                "Maria Aparecida dos Santos Vasconcelos de Albuquerque Cavalcanti Figueiredo", "termo-posse-comissao-longa",
                extras);
        assertThat(c.similaridade()).isGreaterThan(0.985);
        assertThat(c.pixelsDiferentes()).isLessThan(0.01);
    }

    record Comparacao(double similaridade, double pixelsDiferentes) {
    }

    private Comparacao comparar(JsonNode design, String nome, String arquivo) throws Exception {
        return comparar(design, nome, arquivo, java.util.Map.of());
    }

    private Comparacao comparar(JsonNode design, String nome, String arquivo, java.util.Map<String, String> extras)
            throws Exception {
        var valores = RenderDesignCertificadoTest.valores(nome, "12345/DF");
        valores.putAll(extras);
        DadosDesign dados = RenderDesignCertificadoTest.dados(valores);
        BufferedImage tela = ImageIO.read(new ByteArrayInputStream(render.png(design, dados)));
        BufferedImage pdf;
        try (PDDocument doc = Loader.loadPDF(render.pdf(design, dados))) {
            pdf = new PDFRenderer(doc).renderImageWithDPI(0, 96, ImageType.RGB);
        }
        int w = Math.min(tela.getWidth(), pdf.getWidth());
        int h = Math.min(tela.getHeight(), pdf.getHeight());
        assertThat(Math.abs(tela.getWidth() - pdf.getWidth())).as(arquivo + " largura").isLessThanOrEqualTo(2);
        assertThat(Math.abs(tela.getHeight() - pdf.getHeight())).as(arquivo + " altura").isLessThanOrEqualTo(2);
        BufferedImage dif = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        double soma = 0;
        long muito = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int d = Math.abs(cinza(tela.getRGB(x, y)) - cinza(pdf.getRGB(x, y)));
                soma += d;
                if (d > 96) {
                    muito++;
                }
                int v = 255 - Math.min(255, d * 3);
                dif.setRGB(x, y, d > 96 ? 0xD0021B : (v << 16) | (v << 8) | v);
            }
        }
        ImageIO.write(tela, "png", SAIDA.resolve(arquivo + "-tela.png").toFile());
        ImageIO.write(pdf, "png", SAIDA.resolve(arquivo + "-pdf.png").toFile());
        ImageIO.write(dif, "png", SAIDA.resolve(arquivo + "-diferenca.png").toFile());
        double total = (double) w * h;
        return new Comparacao(1 - soma / total / 255, muito / total);
    }

    private static int cinza(int rgb) {
        return (int) (0.299 * ((rgb >> 16) & 255) + 0.587 * ((rgb >> 8) & 255) + 0.114 * (rgb & 255));
    }
}
