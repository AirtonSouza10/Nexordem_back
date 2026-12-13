package com.nexordem.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.nexordem.TestcontainersConfiguration;

/**
 * Fase 7 do hub: pagina publica. Vitrine so com os sistemas marcados para a landing, detalhe do sistema e o
 * "Fale conosco", que grava o pedido, avisa o comercial e descarta robos (armadilha), sem login.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LandingPublicaIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void vitrineMostraSoOsSistemasDaLanding() throws Exception {
        mvc.perform(get("/api/v1/publico/sistemas")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigo", hasItem("GESTAO_COMISSOES_EVENTOS")))
                .andExpect(jsonPath("$[0].nome").isNotEmpty())
                // nada de dados internos na vitrine
                .andExpect(jsonPath("$[0].rotaEntrada").doesNotExist())
                .andExpect(jsonPath("$[0].ativo").doesNotExist());
        mvc.perform(get("/api/v1/publico/sistemas/GESTAO_COMISSOES_EVENTOS")).andExpect(status().isOk())
                .andExpect(jsonPath("$.descricaoLonga").isNotEmpty());

        jdbc.update("update sistema set na_landing = false where codigo = 'GESTAO_COMISSOES_EVENTOS'");
        try {
            mvc.perform(get("/api/v1/publico/sistemas")).andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].codigo", not(hasItem("GESTAO_COMISSOES_EVENTOS"))));
            mvc.perform(get("/api/v1/publico/sistemas/GESTAO_COMISSOES_EVENTOS")).andExpect(status().isNotFound());
        } finally {
            jdbc.update("update sistema set na_landing = true where codigo = 'GESTAO_COMISSOES_EVENTOS'");
        }
    }

    @Test
    void faleConoscoGravaEAvisaOComercialEDescartaRobo() throws Exception {
        String email = "lead-" + UUID.randomUUID().toString().substring(0, 8) + "@teste.local";
        mvc.perform(post("/api/v1/publico/contato").contentType(MediaType.APPLICATION_JSON).content("""
                {"nome":"Ana <b>Lima</b>","email":"%s","telefone":"61 99999-0000","organizacao":"Instituto X",
                 "sistema":"GESTAO_COMISSOES_EVENTOS","mensagem":"Quero uma demonstração."}""".formatted(email)))
                .andExpect(status().isAccepted());
        assertThat(jdbc.queryForObject("select count(*) from contato_comercial where email = ?", Long.class, email))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select sistema_codigo from contato_comercial where email = ?", String.class,
                email)).isEqualTo("GESTAO_COMISSOES_EVENTOS");
        // aviso ao comercial, com o HTML do visitante escapado e resposta para o visitante
        var aviso = jdbc.queryForMap("select destinatario, responder_para, corpo_html from email_mensagem "
                + "where responder_para = ? order by id desc limit 1", email);
        assertThat(aviso.get("destinatario")).isEqualTo("comercial@teste.local");
        assertThat((String) aviso.get("corpo_html")).contains("Ana &lt;b&gt;Lima&lt;/b&gt;").doesNotContain("<b>Lima");

        // robo (armadilha preenchida): mesma resposta, nada gravado
        String robo = "robo-" + UUID.randomUUID().toString().substring(0, 8) + "@teste.local";
        mvc.perform(post("/api/v1/publico/contato").contentType(MediaType.APPLICATION_JSON).content("""
                {"nome":"Robo","email":"%s","mensagem":"spam","site":"http://spam"}""".formatted(robo)))
                .andExpect(status().isAccepted());
        assertThat(jdbc.queryForObject("select count(*) from contato_comercial where email = ?", Long.class, robo))
                .isZero();

        // validacao
        mvc.perform(post("/api/v1/publico/contato").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"\",\"email\":\"x\",\"mensagem\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo", is("VALIDACAO")));
    }
}
