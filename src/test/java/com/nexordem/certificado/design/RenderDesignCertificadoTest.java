package com.nexordem.certificado.design;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.nexordem.exceptions.NegocioException;
import com.nexordem.variaveis.CatalogoVariaveis;
import com.nexordem.variaveis.ContextoVariaveis;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Certificado do editor visual no Chromium: fontes embutidas, acentos, ajuste do nome, condicao e fundo em PDF
 * vetorial. Pula quando a maquina nao tem Chromium (os PDFs ficam em target/amostras-certificado-design).
 */
class RenderDesignCertificadoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static ChromiumCertificados chromium;
    private static RenderDesignCertificado render;
    private static final Path SAIDA = Path.of("target/amostras-certificado-design");

    @BeforeAll
    static void abrir() throws IOException {
        chromium = new ChromiumCertificados("", 1);
        render = new RenderDesignCertificado(chromium, JSON);
        Files.createDirectories(SAIDA);
    }

    @AfterAll
    static void fechar() {
        chromium.fechar();
    }

    static JsonNode exemplo() throws IOException {
        try (InputStream in = new ClassPathResource("certificados/exemplos/classico.json").getInputStream()) {
            return JSON.readTree(in);
        }
    }

    static Map<String, String> valores(String nome, String oab) {
        Map<String, String> v = new HashMap<>(CatalogoVariaveis.exemplos(ContextoVariaveis.CERTIFICADO));
        v.put("participante.nome", nome);
        v.put("participante.oab", oab);
        return v;
    }

    private static final RenderDesignCertificado.Arquivos SEM_ARQUIVOS = id -> null;

    @Test
    void exemploGeraA4PaisagemComFontesTrueTypeEAcentos() throws Exception {
        assumeTrue(chromium.disponivel(), "sem Chromium");
        byte[] pdf = render.pdf(exemplo(), valores("João Conceição Araújo", "12345/DF"), SEM_ARQUIVOS);
        Files.write(SAIDA.resolve("classico.pdf"), pdf);
        try (PDDocument d = Loader.loadPDF(pdf)) {
            assertThat(d.getNumberOfPages()).isEqualTo(1);
            PDRectangle caixa = d.getPage(0).getMediaBox();
            assertThat(caixa.getWidth()).isCloseTo(841.9f, org.assertj.core.data.Offset.offset(1f));
            assertThat(caixa.getHeight()).isCloseTo(595.3f, org.assertj.core.data.Offset.offset(1f));
            String texto = new PDFTextStripper().getText(d);
            assertThat(texto).contains("João Conceição Araújo", "Certificamos que", "OAB 12345/DF",
                    "Ceilândia");
            List<String> fontes = new ArrayList<>();
            for (COSName n : d.getPage(0).getResources().getFontNames()) {
                PDFont f = d.getPage(0).getResources().getFont(n);
                assertThat(f).as(f.getName()).isInstanceOf(PDType0Font.class);
                fontes.add(f.getName());
            }
            assertThat(String.join(" ", fontes)).contains("PlayfairDisplay", "GreatVibes", "EBGaramond", "Montserrat");
        }
    }

    @Test
    void nomeLongoDiminuiAteCaberEmUmaLinha() throws Exception {
        assumeTrue(chromium.disponivel(), "sem Chromium");
        String longo = "Maria Aparecida dos Santos Vasconcelos de Albuquerque Cavalcanti Figueiredo";
        byte[] curto = render.pdf(exemplo(), valores("Ana Lima", ""), SEM_ARQUIVOS);
        byte[] grande = render.pdf(exemplo(), valores(longo, ""), SEM_ARQUIVOS);
        Files.write(SAIDA.resolve("classico-nome-longo.pdf"), grande);
        Medida c = medir(curto, "Ana Lima");
        Medida g = medir(grande, longo);
        // o Chromium escreve o tamanho em px CSS (1pt = 4/3 px): converte de volta para pt
        float curtoPt = c.tamanho() * 0.75f;
        float longoPt = g.tamanho() * 0.75f;
        assertThat(curtoPt).isCloseTo(50f, org.assertj.core.data.Offset.offset(0.6f));
        assertThat(longoPt).isLessThan(curtoPt).isGreaterThanOrEqualTo(22f);
        assertThat(g.linhas()).as("nome numa linha so").isEqualTo(1);
        // cabe na caixa de 221 mm (com folga de arredondamento)
        assertThat(g.largura()).isLessThanOrEqualTo(221f / 25.4f * 72f + 1f);
    }

    @Test
    void elementoCondicionalSomeSemValor() throws Exception {
        assumeTrue(chromium.disponivel(), "sem Chromium");
        byte[] pdf = render.pdf(exemplo(), valores("Ana Lima", ""), SEM_ARQUIVOS);
        try (PDDocument d = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(d)).doesNotContain("OAB");
        }
    }

    @Test
    void fundoEmPdfEntraPorBaixoComoVetor() throws Exception {
        assumeTrue(chromium.disponivel(), "sem Chromium");
        byte[] fundo = fundoVetorial();
        UUID id = UUID.randomUUID();
        ObjectNode d = (ObjectNode) exemplo();
        ObjectNode pagina = (ObjectNode) d.path("paginas").get(0);
        pagina.set("fundo", JSON.createObjectNode().put("tipo", "pdf").put("arquivo", "arquivo:" + id));
        byte[] pdf = render.pdf(d, valores("Ana Lima", ""),
                i -> i.equals(id) ? new ChromiumCertificados.Recurso("application/pdf", fundo) : null);
        Files.write(SAIDA.resolve("classico-fundo-pdf.pdf"), pdf);
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isEqualTo(1);
            String texto = new PDFTextStripper().getText(doc);
            assertThat(texto).contains("FUNDO VETORIAL", "Ana Lima");
            assertThat(imagens(doc.getPage(0).getResources())).as("sem imagem rasterizada").isZero();
            // fundo primeiro (por baixo), depois a frente do Chromium
            assertThat(texto.indexOf("FUNDO VETORIAL")).isLessThan(texto.indexOf("Ana Lima"));
        }
    }

    @Test
    void validadorRecusaCssUrlFonteForaDoCatalogoEArquivoExterno() throws Exception {
        ObjectNode d = (ObjectNode) exemplo();
        ObjectNode titulo = (ObjectNode) d.path("paginas").get(0).path("elementos").get(2).path("props");
        titulo.put("cor", "red;background:url(https://x)");
        assertThatThrownBy(() -> ValidadorDesign.validar(d)).isInstanceOf(NegocioException.class)
                .hasMessageContaining("Cor inválida");
        titulo.put("cor", "#123456");
        titulo.put("fonte", "Comic Sans");
        assertThatThrownBy(() -> ValidadorDesign.validar(d)).hasMessageContaining("Fonte não disponível");
        titulo.put("fonte", "Inter");
        ((ObjectNode) d.path("paginas").get(0)).set("fundo",
                JSON.createObjectNode().put("tipo", "imagem").put("arquivo", "https://exemplo.com/a.png"));
        assertThatThrownBy(() -> ValidadorDesign.validar(d)).hasMessageContaining("arquivos enviados ao sistema");
        ((ObjectNode) d.path("paginas").get(0)).set("fundo", JSON.createObjectNode().put("tipo", "cor").put("cor",
                "#ffffff"));
        ValidadorDesign.validar(d);
        d.put("versao", 2);
        assertThatThrownBy(() -> ValidadorDesign.validar(d)).hasMessageContaining("Versão");
    }

    @Test
    void textosResolvemVariaveisSecoesEMantemQuebras() {
        Map<String, String> v = Map.of("a", "Ana", "b", "");
        assertThat(RenderDesignCertificado.texto("Olá {{a}}\n{{#b}}tem b{{/b}}{{^b}}sem b{{/b}}", v))
                .isEqualTo("Olá Ana\nsem b");
        assertThat(RenderDesignCertificado.qrSvg("https://x/validar/1", "#1f2a44"))
                .startsWith("data:image/svg+xml;base64,");
    }

    @Test
    void catalogoDeFontesBateComOsArquivos() {
        for (String a : FontesCertificado.ARQUIVOS) {
            assertThat(FontesCertificado.conteudo(a)).as(a).isNotEmpty();
        }
        assertThat(FontesCertificado.conteudo("../application.properties")).isNull();
    }

    record Medida(float tamanho, int linhas, float largura) {
    }

    /** Tamanho da fonte, numero de linhas e largura do trecho `alvo` no PDF. */
    static Medida medir(byte[] pdf, String alvo) throws IOException {
        List<TextPosition> todas = new ArrayList<>();
        PDFTextStripper s = new PDFTextStripper() {
            @Override
            protected void writeString(String text, List<TextPosition> pos) throws IOException {
                todas.addAll(pos);
                super.writeString(text, pos);
            }
        };
        try (PDDocument d = Loader.loadPDF(pdf)) {
            s.getText(d);
        }
        // texto sem espacos e, para cada caractere, a posicao de onde veio (ligaduras como "qu" valem 2)
        StringBuilder juntos = new StringBuilder();
        List<TextPosition> origem = new ArrayList<>();
        for (TextPosition t : todas) {
            String u = t.getUnicode().replace(" ", "");
            for (int i = 0; i < u.length(); i++) {
                juntos.append(u.charAt(i));
                origem.add(t);
            }
        }
        String semEspaco = alvo.replace(" ", "");
        int ini = juntos.indexOf(semEspaco);
        assertThat(ini).as("texto \"" + alvo + "\" no PDF").isGreaterThanOrEqualTo(0);
        List<TextPosition> trecho = origem.subList(ini, ini + semEspaco.length()).stream().distinct().toList();
        float tamanho = trecho.get(0).getFontSizeInPt();
        double yMin = trecho.stream().mapToDouble(TextPosition::getYDirAdj).min().orElse(0);
        double yMax = trecho.stream().mapToDouble(TextPosition::getYDirAdj).max().orElse(0);
        // mesma linha de base (tolerancia de meia letra); senao, conta como quebra
        long linhas = yMax - yMin < tamanhoTrecho(trecho) / 2 ? 1 : 2;
        float x0 = (float) trecho.stream().mapToDouble(TextPosition::getXDirAdj).min().orElse(0);
        float x1 = (float) trecho.stream().mapToDouble(t -> t.getXDirAdj() + t.getWidthDirAdj()).max().orElse(0);
        return new Medida(tamanho, (int) linhas, x1 - x0);
    }

    private static float tamanhoTrecho(List<TextPosition> trecho) {
        return trecho.get(0).getFontSizeInPt();
    }

    private static int imagens(org.apache.pdfbox.pdmodel.PDResources r) throws IOException {
        if (r == null) {
            return 0;
        }
        int n = 0;
        for (COSName nome : r.getXObjectNames()) {
            PDXObject x = r.getXObject(nome);
            if (x instanceof PDImageXObject) {
                n++;
            } else if (x instanceof PDFormXObject f) {
                n += imagens(f.getResources());
            }
        }
        return n;
    }

    /** PDF so com vetores e texto, como um fundo feito no Illustrator/Canva. */
    static byte[] fundoVetorial() throws IOException {
        try (PDDocument d = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDRectangle a4 = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
            PDPage p = new PDPage(a4);
            d.addPage(p);
            try (PDPageContentStream cs = new PDPageContentStream(d, p)) {
                cs.setNonStrokingColor(new java.awt.Color(0x1f, 0x2a, 0x44));
                cs.moveTo(0, a4.getHeight());
                cs.lineTo(170, a4.getHeight());
                cs.lineTo(0, a4.getHeight() - 170);
                cs.closePath();
                cs.fill();
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 8);
                cs.newLineAtOffset(24, 14);
                cs.showText("FUNDO VETORIAL");
                cs.endText();
            }
            d.save(out);
            return out.toByteArray();
        }
    }
}
