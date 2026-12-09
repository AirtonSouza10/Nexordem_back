package com.nexordem.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Unidade;
import com.nexordem.repository.LogotipoRepository;
import com.nexordem.repository.UnidadeRepository;

/** Logotipos do cliente nos PDFs: modelo HTML, editor visual (campo Logotipo), modelos padrao e lista de presenca. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "api.arquivos.diretorio=target/arquivos-teste" })
class LogotipoImpressaoIntegrationTest {

    private static final String ADMIN = "admin@teste.local";
    private static final String ADMIN_SENHA = "SenhaAdminTeste#1";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private LogotipoRepository logotipoRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;

    private String admin;
    private Unidade ceilandia;

    @BeforeEach
    void preparar() throws Exception {
        logotipoRepository.deleteAll();
        admin = token();
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        // logotipo geral do cliente (vale para todas as unidades)
        mvc.perform(multipart("/api/v1/logotipos")
                .file(new MockMultipartFile("arquivo", "cliente.png", "image/png", png(800, 200, Color.RED)))
                .param("variante", "PRINCIPAL").header("Authorization", "Bearer " + admin))
                .andExpect(status().isCreated());
    }

    @Test
    void modeloHtmlTrocaAsVariaveisPelosLogotiposComFallbackNoNexordem() throws Exception {
        byte[] pdf = enviar(post("/api/v1/modelos-certificado/pre-visualizar"), """
                {"tipo":"HTML","orientacao":"PAISAGEM","htmlConteudo":"<div>{{unidade.logo}} {{unidade.simbolo}} {{evento.parceiros}}</div>",
                 "cssConteudo":"","verso":false,"unidadeId":%d}""".formatted(ceilandia.getId()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        // logo do cliente (800x200) + simbolo do Nexordem (sem simbolo do cliente), reduzido a 1200 px
        assertThat(imagens(pdf)).containsExactlyInAnyOrder("800x200", "1200x1200");
    }

    @Test
    void campoLogotipoNoModeloComFundo() throws Exception {
        String fundo = mvc.perform(multipart("/api/v1/modelos-certificado/fundos")
                .file(new MockMultipartFile("arquivo", "fundo.png", "image/png", png(1123, 794, Color.WHITE)))
                .header("Authorization", "Bearer " + admin)).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        String fundoId = JsonPath.read(fundo, "$.id");
        String corpo = """
                {"tipo":"IMAGEM_FUNDO","orientacao":"PAISAGEM","imagemFundoId":"%s","verso":false,"campos":[
                 {"tipo":"LOGOTIPO","conteudo":"%s","x":40,"y":5,"largura":20,"altura":12,"fonte":null,"tamanho":0,
                  "cor":null,"alinhamento":"CENTRO","negrito":false,"italico":false}]}""";
        byte[] pdf = enviar(post("/api/v1/modelos-certificado/pre-visualizar"), corpo.formatted(fundoId, "unidade.logo"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(imagens(pdf)).contains("1123x794", "800x200");

        // logotipo sem dizer qual: recusado
        enviar(post("/api/v1/modelos-certificado/pre-visualizar"), corpo.formatted(fundoId, "qualquer"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("CAMPO_INVALIDO"));
    }

    @Test
    void modelosPadraoUsamOLogotipoDaUnidade() throws Exception {
        String json = mvc.perform(get("/api/v1/modelos-certificado").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> htmls = JsonPath.read(json, "$[?(@.padrao == true)].htmlConteudo");
        assertThat(htmls).hasSize(3).allMatch(h -> h.contains("{{unidade.logo") && h.contains("{{evento.parceiros}}"));
        List<String> css = JsonPath.read(json, "$[?(@.padrao == true)].cssConteudo");
        assertThat(css).allMatch(c -> c.contains("Inter"));
    }

    @Test
    void listaDePresencaTemOLogotipoDaUnidade() throws Exception {
        LocalDateTime inicio = LocalDateTime.now().plusDays(5).withNano(0);
        String ev = enviar(post("/api/v1/eventos"), """
                {"unidadeId":%d,"titulo":"Evento com logo","tipo":"PALESTRA","modalidade":"PRESENCIAL",
                 "dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,"permiteListaEspera":false,
                 "gratuito":true,"valorBase":null,"horasLimiteCancelamento":24,"frequenciaMinimaCertificado":75,
                 "publico":true}""".formatted(ceilandia.getId(), inicio, inicio.plusHours(3)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(ev, "$.id");
        byte[] pdf = mvc.perform(get("/api/v1/eventos/" + id + "/presencas/lista.pdf")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray();
        // sem monocromatico do cliente: vai a versao principal dele
        assertThat(imagens(pdf)).containsExactly("800x200");
    }

    @Test
    void emailComLogotipoDaUnidadePorUrlAbsolutaERodapeNexordem() throws Exception {
        String json = enviar(post("/api/v1/modelos-email/pre-visualizar"), """
                {"assunto":"Oi","corpoHtml":"<p>Olá</p>{{unidade.logo}}","codigoInscricao":null,"unidadeId":%d}"""
                .formatted(ceilandia.getId())).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        String corpo = JsonPath.read(json, "$.html");
        String logo = logotipoRepository.findAll().getFirst().arquivoParaImpressao().getId().toString();
        // cabecalho + variavel {{unidade.logo}}: o PNG do cliente por URL absoluta
        assertThat(corpo.split("http://localhost:8080/api/v1/publico/arquivos/" + logo, -1)).hasSize(3);
        assertThat(corpo).contains("width=\"192\" height=\"48\"").contains("Ceilândia").contains("Enviado via");

        // sem logotipo do cliente: o PNG do Nexordem, servido pela API
        logotipoRepository.deleteAll();
        json = enviar(post("/api/v1/modelos-email/pre-visualizar"),
                "{\"assunto\":\"Oi\",\"corpoHtml\":\"<p>Olá</p>\",\"codigoInscricao\":null}").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(json, "$.html"))
                .contains("http://localhost:8080/api/v1/publico/marca/nexordem.png");
        byte[] png = mvc.perform(get("/api/v1/publico/marca/nexordem.png")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray();
        assertThat(ImageIO.read(new java.io.ByteArrayInputStream(png)).getWidth()).isEqualTo(1200);
    }

    private ResultActions enviar(MockHttpServletRequestBuilder req, String corpo) throws Exception {
        return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(corpo)
                .header("Authorization", "Bearer " + admin));
    }

    /** Dimensoes das imagens da primeira pagina (inclusive dentro de formularios do PDF). */
    private static List<String> imagens(byte[] pdf) throws Exception {
        try (var doc = Loader.loadPDF(pdf)) {
            List<String> r = new ArrayList<>();
            coletar(doc.getPage(0).getResources(), r);
            return r;
        }
    }

    private static void coletar(PDResources res, List<String> r) throws Exception {
        if (res == null) {
            return;
        }
        for (COSName n : res.getXObjectNames()) {
            var x = res.getXObject(n);
            if (x instanceof PDImageXObject img) {
                r.add(img.getWidth() + "x" + img.getHeight());
            } else if (x instanceof PDFormXObject f) {
                coletar(f.getResources(), r);
            }
        }
    }

    private static byte[] png(int w, int h, Color cor) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setColor(cor);
        g.fillRect(0, 0, w, h);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private String token() throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + ADMIN + "\",\"senha\":\"" + ADMIN_SENHA + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }
}
