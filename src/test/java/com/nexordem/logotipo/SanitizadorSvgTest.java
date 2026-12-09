package com.nexordem.logotipo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.nexordem.exceptions.NegocioException;

class SanitizadorSvgTest {

    private final SanitizadorSvg sanitizador = new SanitizadorSvg();

    private String limpar(String svg) {
        return new String(sanitizador.sanitizar(svg.getBytes(StandardCharsets.UTF_8)).svg(), StandardCharsets.UTF_8);
    }

    private static String svg(String corpo) {
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" "
                + "viewBox=\"0 0 200 100\">" + corpo + "</svg>";
    }

    @Test
    void mantemDesenhoLegitimo() {
        String r = limpar(svg("<defs><linearGradient id=\"g\"><stop offset=\"0\" stop-color=\"#0B1B3F\"/>"
                + "</linearGradient></defs><rect width=\"10\" height=\"10\" rx=\"2\" fill=\"url(#g)\"/>"
                + "<use xlink:href=\"#g\"/><text x=\"1\" y=\"9\">Unidade</text>"));
        assertThat(r).contains("<rect", "fill=\"url(#g)\"", "<linearGradient", "Unidade", "href=\"#g\"");
        var dim = sanitizador.sanitizar(svg("").getBytes(StandardCharsets.UTF_8));
        assertThat(dim.larguraPx()).isEqualTo(200);
        assertThat(dim.alturaPx()).isEqualTo(100);
        assertThat(dim.removidos()).isEmpty();
    }

    @Test
    void removeScriptEHandlersDeEvento() {
        var res = sanitizador.sanitizar(svg("<script>alert(1)</script><rect onload=\"alert(1)\" "
                + "onclick=\"alert(2)\" width=\"1\" height=\"1\"/><g onmouseover=\"x()\"><circle r=\"1\"/></g>")
                .getBytes(StandardCharsets.UTF_8));
        String r = new String(res.svg(), StandardCharsets.UTF_8);
        assertThat(r).doesNotContainIgnoringCase("script").doesNotContain("onload", "onclick", "onmouseover",
                "alert");
        assertThat(r).contains("<rect", "<circle");
        assertThat(res.removidos()).isNotEmpty();
    }

    @Test
    void removeForeignObjectAnimacoesEIframe() {
        String r = limpar(svg("<foreignObject><body xmlns=\"http://www.w3.org/1999/xhtml\">"
                + "<img src=\"x\" onerror=\"alert(1)\"/></body></foreignObject>"
                + "<a xlink:href=\"#x\"><set attributeName=\"href\" to=\"javascript:alert(1)\"/>"
                + "<animate attributeName=\"href\" values=\"javascript:alert(1)\"/><rect width=\"2\" height=\"2\"/></a>"
                + "<iframe src=\"https://mal.example\"/>"));
        assertThat(r).doesNotContain("foreignObject", "onerror", "<set", "animate", "javascript", "iframe", "<a ");
        assertThat(r).contains("<rect"); // conteudo do link e mantido
    }

    @Test
    void removeLinksJavascriptEReferenciasExternas() {
        String r = limpar(svg("<use xlink:href=\"https://mal.example/sprite.svg#a\"/>"
                + "<use href=\"javascript:alert(1)\"/>"
                + "<image href=\"https://rastreio.example/pixel.png\" width=\"1\" height=\"1\"/>"
                + "<rect style=\"fill:url(https://mal.example/x)\" width=\"1\" height=\"1\"/>"
                + "<rect style=\"behavior:url(x.htc)\" width=\"1\" height=\"1\"/>"
                + "<style>@import url(https://mal.example/a.css);</style>"));
        assertThat(r).doesNotContain("mal.example", "rastreio.example", "javascript", "@import", "behavior");
    }

    @Test
    void mantemImagemEmbutidaSegura() {
        String r = limpar(svg("<image href=\"data:image/png;base64,iVBORw0KGgo=\" width=\"1\" height=\"1\"/>"
                + "<image href=\"data:text/html;base64,PHNjcmlwdD4=\" width=\"1\" height=\"1\"/>"));
        assertThat(r).contains("data:image/png;base64").doesNotContain("text/html");
    }

    @Test
    void bloqueiaXxeEEntidades() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE svg [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
                + svg("<text>&xxe;</text>");
        assertThatThrownBy(() -> limpar(xxe)).isInstanceOf(NegocioException.class);

        String bomba = "<?xml version=\"1.0\"?><!DOCTYPE svg [<!ENTITY a \"aaaaaaaaaa\">"
                + "<!ENTITY b \"&a;&a;&a;&a;&a;&a;&a;&a;&a;&a;\">]>" + svg("<text>&b;</text>");
        assertThatThrownBy(() -> limpar(bomba)).isInstanceOf(NegocioException.class);
    }

    @Test
    void aceitaDoctypeSimplesDoIllustrator() {
        String r = limpar("<?xml version=\"1.0\"?><!DOCTYPE svg PUBLIC \"-//W3C//DTD SVG 1.1//EN\" "
                + "\"http://www.w3.org/Graphics/SVG/1.1/DTD/svg11.dtd\">" + svg("<rect width=\"1\" height=\"1\"/>"));
        assertThat(r).contains("<rect").doesNotContain("DOCTYPE");
    }

    @Test
    void removeElementosEAtributosDeOutrosNamespaces() {
        String r = limpar("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:inkscape=\"http://www.inkscape.org/"
                + "namespaces/inkscape\" inkscape:version=\"1.0\" viewBox=\"0 0 1 1\"><inkscape:grid/>"
                + "<!-- comentario --><rect inkscape:label=\"x\" width=\"1\" height=\"1\"/></svg>");
        assertThat(r).doesNotContain("inkscape:grid", "inkscape:label", "inkscape:version", "comentario");
    }

    @Test
    void recusaArquivoQueNaoESvg() {
        assertThatThrownBy(() -> limpar("<html><body>oi</body></html>")).isInstanceOf(NegocioException.class);
        assertThatThrownBy(() -> limpar("nao e xml")).isInstanceOf(NegocioException.class);
    }

    @Test
    void svgSanitizadoViraPngEmAltaResolucao() {
        byte[] limpo = sanitizador.sanitizar(svg("<rect width=\"200\" height=\"100\" fill=\"#12A594\"/>")
                .getBytes(StandardCharsets.UTF_8)).svg();
        var png = new RenderizadorLogotipo().svgParaPng(limpo);
        assertThat(png.largura()).isEqualTo(2000);
        assertThat(png.altura()).isEqualTo(1000);
        assertThat(png.png()).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
    }
}
