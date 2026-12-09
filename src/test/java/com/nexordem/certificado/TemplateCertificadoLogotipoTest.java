package com.nexordem.certificado;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.Test;

import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.logotipo.LogotiposImpressao;

/** Modelo HTML com as variaveis de logotipo: viram imagens no PDF; a fonte Inter vai embutida. */
class TemplateCertificadoLogotipoTest {

    private final TemplateCertificado template = new TemplateCertificado();

    @Test
    void variaveisDeLogotipoViramImagensEInterVaiEmbutida() throws Exception {
        var logo = imagem(1200, 300, "Instituto <Ágora>");
        Map<String, String> brutos = Map.of("unidade.logo", logo.tag("logo-unidade"), "sistema.logo",
                imagem(600, 168, "Nexordem").tag("logo-sistema"), "evento.parceiros", "");
        var layout = new TemplateCertificado.Layout(
                "<div style=\"font-family: Inter\">{{unidade.logo}}<p>Certificamos que {{participante.nome}}</p>"
                        + "{{sistema.logo}}{{evento.parceiros}}</div>",
                ".logo-unidade { max-height: 20mm; }", null, OrientacaoCertificado.PAISAGEM);

        String html = template.html(layout, Map.of("participante.nome", "Ana"), brutos, false);
        // o nome do logo vai escapado no alt
        assertThat(html).contains("alt=\"Logotipo da Instituto &lt;Ágora&gt;\"").contains("img.logo { max-width: 70mm");

        byte[] pdf = template.pdf(layout, Map.of("participante.nome", "Ana"), brutos, false);
        try (var doc = Loader.loadPDF(pdf)) {
            PDResources r = doc.getPage(0).getResources();
            Set<String> imagens = new HashSet<>();
            for (COSName n : r.getXObjectNames()) {
                if (r.getXObject(n) instanceof PDImageXObject img) {
                    imagens.add(img.getWidth() + "x" + img.getHeight());
                }
            }
            assertThat(imagens).containsExactlyInAnyOrder("1200x300", "600x168");
            Set<String> fontes = new HashSet<>();
            for (COSName n : r.getFontNames()) {
                fontes.add(r.getFont(n).getName());
            }
            assertThat(fontes).anyMatch(f -> f.contains("Inter"));
        }
    }

    private static LogotiposImpressao.Imagem imagem(int w, int h, String nome) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return new LogotiposImpressao.Imagem(out.toByteArray(), w, h, nome, true);
    }
}
