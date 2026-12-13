package com.nexordem.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.repository.UsuarioRepository;

/**
 * Fase 4 do hub: painel do administrador master. Empresas, sistemas liberados, administradores e catalogo, com
 * efeito imediato no acesso e tudo auditado; quem nao e master recebe 403.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PainelMasterIntegrationTest {

    private static final String MASTER = "master.painel@teste.local";
    private static final String SENHA = "SenhaMaster#Painel1";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private PasswordEncoder encoder;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void preparar() {
        if (!usuarios.existsByEmailIgnoreCase(MASTER)) {
            Usuario m = new Usuario();
            m.setNome("Master do painel");
            m.setEmail(MASTER);
            m.setSenhaHash(encoder.encode(SENHA));
            m.setPerfil(Perfil.ADMIN_MASTER);
            usuarios.save(m);
        }
    }

    @Test
    void masterCriaEmpresaLiberaSistemaEOAdministradorEntra() throws Exception {
        String master = token(MASTER, SENHA);
        String slug = "empresa-" + UUID.randomUUID().toString().substring(0, 8);
        long empresa = id(enviar(post("/api/v1/master/empresas"), master, """
                {"nome":"Instituto Teste Ltda","nomeExibicao":"Instituto Teste","slug":"%s","cnpj":""}"""
                .formatted(slug)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.sistemas[0].codigo", is("GESTAO_COMISSOES_EVENTOS")))
                .andExpect(jsonPath("$.sistemas[0].liberado", is(false))));
        // cadastros base criados junto
        assertThat(jdbc.queryForObject("select count(*) from tipo_pessoa where empresa_id = ?", Long.class, empresa))
                .isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from categoria_participante where empresa_id = ?", Long.class,
                empresa)).isEqualTo(7);
        enviar(post("/api/v1/master/empresas"), master, """
                {"nome":"Outra","nomeExibicao":"Outra","slug":"%s"}""".formatted(slug))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("SLUG_DUPLICADO")));

        String email = "admin@" + slug + ".local";
        long admin = id(enviar(post("/api/v1/master/empresas/" + empresa + "/administradores"), master, """
                {"nome":"Admin do instituto","email":"%s","senha":"SenhaInicial#1"}""".formatted(email))
                .andExpect(status().isCreated()));
        // sem sistema liberado ainda: nao entra
        login(email, "SenhaInicial#1").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("SEM_SISTEMA_LIBERADO")));

        enviar(put("/api/v1/master/empresas/" + empresa + "/sistemas/GESTAO_COMISSOES_EVENTOS"), master, "{}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.sistemas[0].vigente", is(true)));
        String tokenAdmin = token(email, "SenhaInicial#1");
        ler("/api/v1/auth/me", tokenAdmin).andExpect(status().isOk())
                .andExpect(jsonPath("$.papel", is("ADMIN_EMPRESA")))
                .andExpect(jsonPath("$.empresa.slug", is(slug)))
                .andExpect(jsonPath("$.sistemas[0].perfil", is("SUPER_ADMIN")));
        ler("/api/v1/unidades", tokenAdmin).andExpect(status().isOk()).andExpect(jsonPath("$.content", empty()));

        // retirar o sistema bloqueia na hora; liberar de novo devolve o acesso
        mvc.perform(delete("/api/v1/master/empresas/" + empresa + "/sistemas/GESTAO_COMISSOES_EVENTOS")
                .header("Authorization", "Bearer " + master)).andExpect(status().isOk())
                .andExpect(jsonPath("$.sistemas[0].situacao", is("SUSPENSA")));
        ler("/api/v1/unidades", tokenAdmin).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("SISTEMA_NAO_LIBERADO")));
        enviar(put("/api/v1/master/empresas/" + empresa + "/sistemas/GESTAO_COMISSOES_EVENTOS"), master, "{}")
                .andExpect(status().isOk());
        ler("/api/v1/unidades", tokenAdmin).andExpect(status().isOk());

        // suspender a empresa
        enviar(patch("/api/v1/master/empresas/" + empresa + "/situacao"), master, "{\"situacao\":\"SUSPENSA\"}")
                .andExpect(status().isOk());
        ler("/api/v1/unidades", tokenAdmin).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("EMPRESA_SUSPENSA")));
        enviar(patch("/api/v1/master/empresas/" + empresa + "/situacao"), master, "{\"situacao\":\"ATIVA\"}")
                .andExpect(status().isOk());

        // senha redefinida e administrador desativado
        enviar(put("/api/v1/master/empresas/" + empresa + "/administradores/" + admin + "/senha"), master,
                "{\"senha\":\"SenhaNova#Admin2\"}").andExpect(status().isOk());
        login(email, "SenhaInicial#1").andExpect(status().isUnauthorized());
        String novo = token(email, "SenhaNova#Admin2");

        // o administrador ve na auditoria da empresa o que o master fez
        ler("/api/v1/auditoria?entidade=EmpresaSistema", novo).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", not(empty())));

        // o que o administrador faz na empresa entra na auditoria do painel master, com o papel e a empresa
        enviar(post("/api/v1/unidades"), novo, """
                {"nome":"Sede do instituto","tipo":"SEDE","cidade":"Recife","uf":"PE"}""")
                .andExpect(status().isCreated());
        ler("/api/v1/master/auditoria?empresaId=" + empresa + "&autor=ADMIN_EMPRESA", master)
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].entidade", is("Unidade")))
                .andExpect(jsonPath("$.content[0].usuarioPapel", is("ADMIN_EMPRESA")))
                .andExpect(jsonPath("$.content[0].empresaNome", is("Instituto Teste")));
        ler("/api/v1/master/auditoria?empresaId=" + empresa + "&autor=ADMIN_MASTER&entidade=EmpresaSistema", master)
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[0].usuarioNome", is("Master do painel")));
        // usuarios comuns ficam de fora da consulta do master
        ler("/api/v1/master/auditoria?autor=MEMBRO", master).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("AUTOR_INVALIDO")));
        ler("/api/v1/master/auditoria", novo).andExpect(status().isForbidden());

        enviar(patch("/api/v1/master/empresas/" + empresa + "/administradores/" + admin + "/status"), master,
                "{\"ativo\":false}").andExpect(status().isOk()).andExpect(jsonPath("$.ativo", is(false)));
        login(email, "SenhaNova#Admin2").andExpect(status().isUnauthorized());

        // busca na lista
        ler("/api/v1/master/empresas?busca=" + slug, master).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].usuarios", is(1)))
                .andExpect(jsonPath("$.content[0].sistemas", hasItem("GESTAO_COMISSOES_EVENTOS")));
    }

    @Test
    void administradorDeEmpresaNaoAcessaOPainelMaster() throws Exception {
        String admin = token("admin@teste.local", "SenhaAdminTeste#1");
        ler("/api/v1/master/empresas", admin).andExpect(status().isForbidden());
        enviar(post("/api/v1/master/empresas"), admin, """
                {"nome":"X","nomeExibicao":"X","slug":"tentativa-admin"}""").andExpect(status().isForbidden());
        ler("/api/v1/master/sistemas", admin).andExpect(status().isForbidden());
        // e o master continua fora dos dados das empresas
        ler("/api/v1/pessoas", token(MASTER, SENHA)).andExpect(status().isForbidden());
    }

    @Test
    void catalogoDeSistemasEditavelEAuditado() throws Exception {
        String master = token(MASTER, SENHA);
        String json = ler("/api/v1/master/sistemas", master).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigo", is("GESTAO_COMISSOES_EVENTOS"))).andReturn().getResponse()
                .getContentAsString();
        String descricao = JsonPath.read(json, "$[0].descricaoCurta");
        String nome = JsonPath.read(json, "$[0].nome");
        String icone = JsonPath.read(json, "$[0].icone");
        String cor = JsonPath.read(json, "$[0].cor");
        String longa = JsonPath.read(json, "$[0].descricaoLonga");

        enviar(put("/api/v1/master/sistemas/1"), master, """
                {"nome":"%s","descricaoCurta":"Texto novo da vitrine","descricaoLonga":null,"icone":"%s","cor":"%s",
                 "ativo":true,"naLanding":true,"ordem":1}""".formatted(nome, icone, cor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.descricaoCurta", is("Texto novo da vitrine")));
        enviar(put("/api/v1/master/sistemas/1"), master, """
                {"nome":"%s","descricaoCurta":"x","icone":"%s","cor":"azul","ativo":true,"naLanding":true,"ordem":1}"""
                .formatted(nome, icone)).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select count(*) from auditoria where entidade = 'Sistema' and entidade_id = 1 "
                + "and empresa_id is null", Long.class)).isPositive();

        // volta o texto original
        enviar(put("/api/v1/master/sistemas/1"), master, """
                {"nome":"%s","descricaoCurta":"%s","descricaoLonga":%s,"icone":"%s","cor":"%s","ativo":true,
                 "naLanding":true,"ordem":1}""".formatted(nome, descricao,
                longa == null ? "null" : "\"" + longa.replace("\"", "\\\"") + "\"", icone, cor))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ apoio

    private ResultActions login(String email, String senha) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}"));
    }

    private String token(String email, String senha) throws Exception {
        String json = login(email, senha).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }

    private ResultActions enviar(MockHttpServletRequestBuilder req, String token, String json) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions ler(String url, String token) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + token));
    }

    private static long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
}
