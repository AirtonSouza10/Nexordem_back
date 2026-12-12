package com.nexordem.certificado.design;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.nexordem.certificado.CampoPosicionado;
import com.nexordem.certificado.CampoPosicionado.Alinhamento;
import com.nexordem.certificado.CampoPosicionado.Fonte;
import com.nexordem.certificado.CampoPosicionado.Tipo;
import com.nexordem.certificado.FundoCertificadoPdf;
import com.nexordem.certificado.TemplateCertificado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.service.MigracaoModelosCertificadoService;
import com.nexordem.service.QrCodeService;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Conversao dos modelos antigos com imagem de fundo e comparacao do PDF antigo com o novo. */
class ConversorModeloFundoTest {

    private static final UUID FUNDO = UUID.fromString("8a3c2f6e-1b7d-4c55-9a0e-2f4b6d8e0a11");
    private static final String URL = "https://exemplo/validar/8F2K-91QX-7TZ3";
    private static ChromiumCertificados chromium;

    @BeforeAll
    static void abrir() {
        chromium = new ChromiumCertificados("", 1);
    }

    @AfterAll
    static void fechar() {
        chromium.fechar();
    }

    static List<CampoPosicionado> campos() {
        return List.of(
                new CampoPosicionado(Tipo.TEXTO, "CERTIFICADO", 10, 12, 80, 0, Fonte.SERIF, 40, "#1A3A6B",
                        Alinhamento.CENTRO, true, false),
                new CampoPosicionado(Tipo.TEXTO, "{{participante.nome}}", 10, 35, 80, 0, Fonte.SERIF, 28, "#000000",
                        Alinhamento.CENTRO, true, true),
                new CampoPosicionado(Tipo.TEXTO, "participou do {{evento.titulo}} & do <painel>, com carga de "
                        + "{{certificado.cargaHoraria}}.", 15, 48, 70, 0, Fonte.SANS, 14, "#333333",
                        Alinhamento.CENTRO, false, false),
                new CampoPosicionado(Tipo.QRCODE, null, 85, 78, 10, 0, null, 0, null, null, false, false),
                new CampoPosicionado(Tipo.TEXTO, "Código {{certificado.codigo}}", 60, 92, 34, 0, Fonte.MONO, 9,
                        "#555555", Alinhamento.DIREITA, false, false),
                new CampoPosicionado(Tipo.ASSINATURAS, null, 15, 68, 60, 22, Fonte.SERIF, 11, "#000000", null,
                        false, false),
                new CampoPosicionado(Tipo.LOGOTIPO, "unidade.logo", 5, 3, 20, 10, null, 0, null, null, false,
                        false));
    }

    @Test
    void cadaCampoVaiParaAMesmaPosicaoEmMmComAsFontesEquivalentes() {
        var r = ConversorModeloFundo.converter(OrientacaoCertificado.PAISAGEM, FUNDO, false, 297.0 / 210, campos(),
                false);
        JsonNode d = r.design();
        ValidadorDesign.validar(d);
        assertThat(d.path("pagina").path("largura").asDouble()).isEqualTo(297);
        assertThat(d.path("paginas")).hasSize(1);
        JsonNode fundo = d.path("paginas").get(0).path("fundo");
        assertThat(fundo.path("tipo").asString()).isEqualTo("imagem");
        assertThat(fundo.path("arquivo").asString()).isEqualTo("arquivo:" + FUNDO);
        JsonNode els = d.path("paginas").get(0).path("elementos");
        assertThat(els).hasSize(7);

        JsonNode titulo = els.get(0);
        assertThat(titulo.path("x").asDouble()).isEqualTo(29.7);
        assertThat(titulo.path("y").asDouble()).as("menos meia entrelinha").isEqualTo(23.79);
        assertThat(titulo.path("largura").asDouble()).isEqualTo(237.6);
        assertThat(titulo.path("altura").asDouble()).as("altura minima de uma linha").isGreaterThan(17);
        assertThat(titulo.path("props").path("fonte").asString()).isEqualTo("EB Garamond");
        assertThat(titulo.path("props").path("peso").asInt()).isEqualTo(600);
        assertThat(titulo.path("props").path("cor").asString()).isEqualTo("#1a3a6b");

        JsonNode nome = els.get(1);
        assertThat(nome.path("nome").asString()).isEqualTo("Nome do participante");
        assertThat(nome.path("props").path("ajuste").asString()).isEqualTo("reduzir");
        assertThat(nome.path("props").path("quebrar").asBoolean(true)).isFalse();
        assertThat(nome.path("props").path("italico").asBoolean()).isTrue();

        assertThat(els.get(2).path("props").path("texto").asString()).as("texto puro escapado")
                .contains("&amp; do &lt;painel&gt;").contains("{{evento.titulo}}");
        assertThat(els.get(2).path("props").path("fonte").asString()).isEqualTo("Inter");
        assertThat(els.get(3).path("tipo").asString()).isEqualTo("qrcode");
        assertThat(els.get(3).path("largura").asDouble()).isEqualTo(els.get(3).path("altura").asDouble());
        assertThat(els.get(3).path("props").path("conteudo").asString()).isEqualTo("{{certificado.urlValidacao}}");
        assertThat(els.get(4).path("props").path("alinhamento").asString()).isEqualTo("direita");
        assertThat(els.get(5).path("tipo").asString()).isEqualTo("assinaturas");
        assertThat(els.get(6).path("props").path("chave").asString()).isEqualTo("unidade.logo");
        assertThat(r.avisos()).singleElement().asString().contains("monoespaçada");
    }

    @Test
    void retratoFundoPdfEVersoViramPaginaComProgramacaoEAvisos() {
        var r = ConversorModeloFundo.converter(OrientacaoCertificado.RETRATO, FUNDO, true, 0, List.of(
                new CampoPosicionado(Tipo.TEXTO, "{{#certificado.funcao}}como {{certificado.funcao}}{{/certificado.funcao}}",
                        10, 50, 80, 0, Fonte.SANS, 12, null, null, false, false)),
                true);
        ValidadorDesign.validar(r.design());
        assertThat(r.design().path("pagina").path("orientacao").asString()).isEqualTo("RETRATO");
        assertThat(r.design().path("paginas").get(0).path("fundo").path("tipo").asString()).isEqualTo("pdf");
        assertThat(r.design().path("paginas")).hasSize(2);
        assertThat(r.design().path("paginas").get(1).path("elementos").get(1).path("tipo").asString())
                .isEqualTo("programacao");
        assertThat(r.avisos()).hasSize(2).anyMatch(a -> a.contains("seções condicionais"))
                .anyMatch(a -> a.contains("verso"));
    }

    @Test
    void imagemForaDaProporcaoAvisaQueVaiSerRecortada() {
        var r = ConversorModeloFundo.converter(OrientacaoCertificado.PAISAGEM, FUNDO, false, 1.0, List.of(), false);
        assertThat(r.avisos()).singleElement().asString().contains("proporção");
    }

    /** O PDF do modelo convertido fica parecido com o do antigo (mesmo fundo e posicoes; so a fonte muda). */
    @Test
    void pdfConvertidoFicaParecidoComOAntigo() throws Exception {
        assumeTrue(chromium.disponivel(), "sem Chromium");
        byte[] png = png();
        Map<String, String> v = RenderDesignCertificadoTest.valores("José Antônio da Conceição", "12345/DF");
        v.put("certificado.urlValidacao", URL);
        TemplateCertificado template = new TemplateCertificado();
        byte[] antigo = new FundoCertificadoPdf(new QrCodeService()).gerar(new FundoCertificadoPdf.Dados(
                OrientacaoCertificado.PAISAGEM, new FundoCertificadoPdf.Fundo(png, "image/png"), campos(),
                t -> template.puro(t, v), URL,
                List.of(new FundoCertificadoPdf.AssinaturaImagem("Dra. Ana Lúcia Ribeiro", "Presidente da Subseção",
                        null), new FundoCertificadoPdf.AssinaturaImagem("Dr. Carlos Eduardo Lima",
                                "Presidente da Comissão", null)),
                null, null));
        var r = ConversorModeloFundo.converter(OrientacaoCertificado.PAISAGEM, FUNDO, false, 1754.0 / 1240,
                campos(), false);
        DadosDesign base = RenderDesignCertificadoTest.dados(v);
        DadosDesign dados = new DadosDesign(base.valores(), base.assinaturas(), null, base.programacao(), List.of(),
                id -> FUNDO.equals(id) ? new ChromiumCertificados.Recurso("image/png", png) : null);
        byte[] novo = new RenderDesignCertificado(chromium, new ObjectMapper()).pdf(r.design(), dados);
        Path saida = Path.of("target/amostras-certificado-design");
        Files.createDirectories(saida);
        Files.write(saida.resolve("convertido-antigo.pdf"), antigo);
        Files.write(saida.resolve("convertido-novo.pdf"), novo);
        try (var doc = Loader.loadPDF(novo)) {
            String texto = new PDFTextStripper().getText(doc).replaceAll("\\s+", " ");
            assertThat(texto).contains("José Antônio da Conceição", "& do <painel>", "Dra. Ana Lúcia Ribeiro");
        }
        double s = MigracaoModelosCertificadoService.similaridade(antigo, novo);
        assertThat(s).as("similaridade %.3f", s).isGreaterThan(0.93);
        assertThat(MigracaoModelosCertificadoService.similaridade(antigo, antigo)).isEqualTo(1.0);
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
}
