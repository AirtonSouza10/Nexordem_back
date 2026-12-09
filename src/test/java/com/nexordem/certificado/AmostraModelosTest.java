package com.nexordem.certificado;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.ModeloCertificado;
import com.nexordem.repository.ModeloCertificadoRepository;

/** Gera os modelos padrao com dados de exemplo (PDF e PNG em target/amostras-certificado) e confere as paginas. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
class AmostraModelosTest {

    @Autowired
    private ModeloCertificadoRepository modelos;
    @Autowired
    private TemplateCertificado template;
    @Autowired
    private ContextoCertificado contexto;

    @Test
    @Transactional
    void modelosPadraoGeramUmaPaginaPorLado() throws Exception {
        Path dir = Path.of("target/amostras-certificado");
        Files.createDirectories(dir);
        for (ModeloCertificado m : modelos.findAll().stream().filter(ModeloCertificado::isPadrao).toList()) {
            var ctx = contexto.ficticio(template, null, null);
            var layout = new TemplateCertificado.Layout(m.getHtmlConteudo(), m.getCssConteudo(), m.getVersoHtml(),
                    m.getOrientacao());
            byte[] pdf = template.pdf(layout, ctx.valores(), ctx.brutos(), true);
            String nome = m.getNome().replaceAll("[^A-Za-z]", "");
            Files.write(dir.resolve(nome + ".pdf"), pdf);
            try (var doc = Loader.loadPDF(pdf)) {
                assertThat(doc.getNumberOfPages()).as(m.getNome()).isEqualTo(2);
                for (int i = 0; i < doc.getNumberOfPages(); i++) {
                    BufferedImage img = new PDFRenderer(doc).renderImageWithDPI(i, 60);
                    ImageIO.write(img, "png", new File(dir.toFile(), nome + "-" + (i + 1) + ".png"));
                }
            }
        }
    }
}
