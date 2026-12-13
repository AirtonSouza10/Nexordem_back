package com.nexordem.certificado.design;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.exceptions.NegocioException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** Modelos de fabrica do editor visual e o modo "so conteudo". */
class TemplatesCertificadoFabricaTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TemplatesCertificadoFabrica FABRICA = new TemplatesCertificadoFabrica(null, null, JSON);
    private static ChromiumCertificados chromium;

    @BeforeAll
    static void abrir() {
        chromium = new ChromiumCertificados("", 1);
    }

    @AfterAll
    static void fechar() {
        chromium.fechar();
    }

    @Test
    void temSeteModelosValidosComValidacaoEOrientacaoCerta() {
        List<TemplatesCertificadoFabrica.Definicao> defs = FABRICA.definicoes();
        assertThat(defs).extracting(TemplatesCertificadoFabrica.Definicao::chave).containsExactly("classico",
                "moderno", "institucional", "minimalista", "moldura-dourada", "retrato-palestrante", "termo-posse");
        for (var d : defs) {
            JsonNode design = FABRICA.design(d.chave());
            assertThat(design.path("pagina").path("orientacao").asString()).as(d.chave())
                    .isEqualTo(d.orientacao().name());
            String texto = design.toString();
            assertThat(texto).as(d.chave() + " tem o nome, o texto e a validacao")
                    .contains("{{participante.nome}}", "\"qrcode\"");
            for (JsonNode p : design.path("paginas")) {
                for (JsonNode e : p.path("elementos")) {
                    if (e.path("editavel").asBoolean(false)) {
                        assertThat(e.path("tipo").asString()).as("só textos são editáveis").isEqualTo("texto");
                    }
                }
            }
        }
        assertThat(defs.stream().filter(d -> d.orientacao() == OrientacaoCertificado.RETRATO)).hasSize(2);
    }

    @Test
    void termoDePosseEmPeComOsBlocosDoDocumento() {
        var def = FABRICA.definicoes().stream().filter(d -> d.chave().equals("termo-posse")).findFirst()
                .orElseThrow();
        assertThat(def.categoria()).isEqualTo(com.nexordem.enumerator.CategoriaCertificado.POSSE);
        JsonNode design = FABRICA.design("termo-posse");
        assertThat(design.path("pagina").path("largura").asDouble()).isEqualTo(210);
        assertThat(design.path("pagina").path("altura").asDouble()).isEqualTo(297);
        assertThat(design.path("paginas")).hasSize(1);
        JsonNode corpo = elemento(design, "corpo").path("props");
        assertThat(corpo.path("texto").asString()).contains("{{posse.data | extenso}}", "<b>{{participante.nome}}</b>",
                "<b>{{posse.comissao | maiusculas}}</b>", "{{posse.mandato}}", "artigo 53");
        assertThat(corpo.path("alinhamento").asString()).isEqualTo("justificado");
        assertThat(corpo.path("recuoPrimeiraLinha").asDouble()).isEqualTo(12.7);
        assertThat(elemento(design, "cabecalho").path("props").path("texto").asString())
                .contains("{{unidade.descricao | maiusculas}}");
        assertThat(elemento(design, "assinatura-presidente").path("props").path("indice").asInt()).isEqualTo(1);
        assertThat(elemento(design, "logo").path("props").path("chave").asString()).isEqualTo("unidade.logo");
        assertThat(elemento(design, "qr").path("oculto").asBoolean()).as("QR oculto por padrão").isTrue();
        assertThat(elemento(design, "validacao").path("oculto").asBoolean()).isTrue();
        for (JsonNode e : design.path("paginas").get(0).path("elementos")) {
            if (e.path("tipo").asString().equals("texto")) {
                assertThat(e.path("editavel").asBoolean()).as(e.path("id").asString() + " editável").isTrue();
            }
        }
        ValidadorDesign.validar(design, java.util.Set.of());

        ObjectNode recuoGrande = (ObjectNode) design.deepCopy();
        elemento(recuoGrande, "corpo").withObject("props").put("recuoPrimeiraLinha", 60);
        assertThatThrownBy(() -> ValidadorDesign.validar(recuoGrande, java.util.Set.of()))
                .isInstanceOf(NegocioException.class).hasMessageContaining("recuoPrimeiraLinha");
    }

    @Test
    void todosGeramPdfComONomeLongoDentroDaPagina() throws Exception {
        assumeTrue(chromium.disponivel(), "sem Chromium");
        RenderDesignCertificado render = new RenderDesignCertificado(chromium, JSON);
        Path saida = Path.of("target/amostras-certificado-design");
        Files.createDirectories(saida);
        String nome = "Maria Aparecida dos Santos Vasconcelos de Albuquerque Cavalcanti Figueiredo";
        for (var d : FABRICA.definicoes()) {
            byte[] pdf = render.pdf(FABRICA.design(d.chave()),
                    RenderDesignCertificadoTest.dados(RenderDesignCertificadoTest.valores(nome, "12345/DF")));
            Files.write(saida.resolve("fabrica-" + d.chave() + ".pdf"), pdf);
            try (PDDocument doc = Loader.loadPDF(pdf)) {
                String texto = new PDFTextStripper().getText(doc).replaceAll("\\s+", " ");
                assertThat(texto).as(d.chave()).contains(nome, "Dra. Ana Lúcia Ribeiro");
            }
        }
    }

    @Test
    void modoConteudoAceitaSoOsTextosEditaveis() {
        JsonNode original = FABRICA.design("institucional");
        ObjectNode novo = (ObjectNode) original.deepCopy();
        ObjectNode titulo = elemento(novo, "titulo");
        titulo.withObject("props").put("texto", "CERTIFICADO DE HONRA");
        ConteudoDesign.exigirSoTextosEditaveis(original, novo);

        ObjectNode moveu = (ObjectNode) original.deepCopy();
        elemento(moveu, "titulo").put("x", 10);
        assertThatThrownBy(() -> ConteudoDesign.exigirSoTextosEditaveis(original, moveu))
                .isInstanceOf(NegocioException.class).hasMessageContaining("textos marcados");

        ObjectNode corpo = (ObjectNode) original.deepCopy();
        elemento(corpo, "corpo").withObject("props").put("texto", "outro texto");
        assertThatThrownBy(() -> ConteudoDesign.exigirSoTextosEditaveis(original, corpo))
                .as("o corpo não está marcado como editável").isInstanceOf(NegocioException.class);

        ObjectNode cor = (ObjectNode) original.deepCopy();
        elemento(cor, "titulo").withObject("props").put("cor", "#ff0000");
        assertThatThrownBy(() -> ConteudoDesign.exigirSoTextosEditaveis(original, cor))
                .isInstanceOf(NegocioException.class);
    }

    private static ObjectNode elemento(JsonNode design, String id) {
        for (JsonNode e : design.path("paginas").get(0).path("elementos")) {
            if (id.equals(e.path("id").asString())) {
                return (ObjectNode) e;
            }
        }
        throw new AssertionError(id);
    }
}
