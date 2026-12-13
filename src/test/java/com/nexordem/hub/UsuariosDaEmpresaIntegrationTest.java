package com.nexordem.hub;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
 * Fase 6 do hub: o administrador da empresa gerencia os usuarios dela e o acesso de cada um aos sistemas liberados.
 * Regras no back: so sistemas liberados, so perfis do sistema, nunca ADMIN_MASTER, sem tirar o proprio acesso de
 * administrador, e nada de outra empresa.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UsuariosDaEmpresaIntegrationTest {

    private static final String MASTER = "master.usuarios@teste.local";
    private static final String SENHA = "SenhaMaster#Usuarios1";
    private static final String GESTAO = "GESTAO_COMISSOES_EVENTOS";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private PasswordEncoder encoder;

    private String master;

    @BeforeEach
    void preparar() throws Exception {
        if (!usuarios.existsByEmailIgnoreCase(MASTER)) {
            Usuario m = new Usuario();
            m.setNome("Master dos usuarios");
            m.setEmail(MASTER);
            m.setSenhaHash(encoder.encode(SENHA));
            m.setPerfil(Perfil.ADMIN_MASTER);
            usuarios.save(m);
        }
        master = token(MASTER, SENHA);
    }

    @Test
    void administradorDaAcessoPorSistemaComAsRegras() throws Exception {
        Empresa e = novaEmpresa();
        enviar(put("/api/v1/master/empresas/" + e.id + "/sistemas/" + GESTAO), master, "{}").andExpect(status().isOk());
        String admin = token(e.adminEmail, "SenhaAdmin#Hub1");

        ler("/api/v1/usuarios/sistemas-disponiveis", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigo", is(GESTAO)))
                .andExpect(jsonPath("$[0].perfis", hasItem("EQUIPE_EVENTO")));

        // membro com acesso ao sistema, como equipe de evento
        String email = "equipe@" + e.slug + ".local";
        long membro = id(enviar(post("/api/v1/usuarios"), admin, """
                {"nome":"Equipe","email":"%s","senha":"SenhaEquipe#1","administrador":false,
                 "acessos":[{"sistema":"%s","perfil":"EQUIPE_EVENTO"}]}""".formatted(email, GESTAO))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.administrador", is(false)))
                .andExpect(jsonPath("$.acessos[0].sistema", is(GESTAO)))
                .andExpect(jsonPath("$.acessos[0].perfil", is("EQUIPE_EVENTO")))
                .andExpect(jsonPath("$.acessos[0].ativo", is(true))));
        String tokenMembro = token(email, "SenhaEquipe#1");
        ler("/api/v1/auth/me", tokenMembro).andExpect(jsonPath("$.papel", is("MEMBRO")))
                .andExpect(jsonPath("$.sistemas[0].perfil", is("EQUIPE_EVENTO")));
        // membro nao gerencia usuarios
        ler("/api/v1/usuarios", tokenMembro).andExpect(status().isForbidden());

        // perfis que o sistema nao aceita, master e sistema inexistente
        for (String perfil : new String[] { "SUPER_ADMIN", "ADMIN_MASTER" }) {
            enviar(put("/api/v1/usuarios/" + membro), admin, """
                    {"nome":"Equipe","email":"%s","acessos":[{"sistema":"%s","perfil":"%s"}]}"""
                    .formatted(email, GESTAO, perfil)).andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo", is("PERFIL_INVALIDO")));
        }
        enviar(post("/api/v1/usuarios"), admin, """
                {"nome":"X","email":"x@%s.local","senha":"SenhaX#12345","perfil":"ADMIN_MASTER"}"""
                .formatted(e.slug)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("PERFIL_INVALIDO")));
        enviar(put("/api/v1/usuarios/" + membro), admin, """
                {"nome":"Equipe","email":"%s","acessos":[{"sistema":"SISTEMA_FUTURO","perfil":"GESTOR"}]}"""
                .formatted(email)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("SISTEMA_NAO_LIBERADO")));
        enviar(put("/api/v1/usuarios/" + membro), admin, """
                {"nome":"Equipe","email":"%s","acessos":[]}""".formatted(email))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("ACESSO_OBRIGATORIO")));

        // o administrador nao tira o proprio acesso de administrador
        enviar(put("/api/v1/usuarios/" + e.adminId), admin, """
                {"nome":"Admin","email":"%s","acessos":[{"sistema":"%s","perfil":"GESTOR"}]}"""
                .formatted(e.adminEmail, GESTAO)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("ALTERAR_PROPRIO_PERFIL")));

        // promover a administrador e voltar a membro (o perfil no sistema vale na hora)
        enviar(put("/api/v1/usuarios/" + membro), admin, """
                {"nome":"Equipe","email":"%s","administrador":true}""".formatted(email))
                .andExpect(status().isOk()).andExpect(jsonPath("$.administrador", is(true)));
        ler("/api/v1/auth/me", tokenMembro).andExpect(jsonPath("$.papel", is("ADMIN_EMPRESA")));
        enviar(put("/api/v1/usuarios/" + membro), admin, """
                {"nome":"Equipe","email":"%s","administrador":false,
                 "acessos":[{"sistema":"%s","perfil":"EQUIPE_EVENTO"}]}""".formatted(email, GESTAO))
                .andExpect(status().isOk()).andExpect(jsonPath("$.administrador", is(false)));
        ler("/api/v1/auth/me", tokenMembro).andExpect(jsonPath("$.papel", is("MEMBRO")))
                .andExpect(jsonPath("$.sistemas[0].perfil", is("EQUIPE_EVENTO")));

        // tudo auditado
        ler("/api/v1/auditoria?entidade=Usuario", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].entidade", is("Usuario")));

        // sistema retirado da empresa: a gestao de usuarios continua, mas nao da acesso a ele
        mvc.perform(delete("/api/v1/master/empresas/" + e.id + "/sistemas/" + GESTAO).header("Authorization",
                "Bearer " + master)).andExpect(status().isOk());
        ler("/api/v1/usuarios", admin).andExpect(status().isOk());
        ler("/api/v1/usuarios/sistemas-disponiveis", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
        enviar(post("/api/v1/usuarios"), admin, """
                {"nome":"Novo","email":"novo@%s.local","senha":"SenhaNovo#123",
                 "acessos":[{"sistema":"%s","perfil":"EQUIPE_EVENTO"}]}""".formatted(e.slug, GESTAO))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("SISTEMA_NAO_LIBERADO")));
    }

    @Test
    void administradorNaoVeUsuarioDeOutraEmpresa() throws Exception {
        Empresa a = novaEmpresa();
        Empresa b = novaEmpresa();
        for (Empresa e : new Empresa[] { a, b }) {
            enviar(put("/api/v1/master/empresas/" + e.id + "/sistemas/" + GESTAO), master, "{}")
                    .andExpect(status().isOk());
        }
        String adminA = token(a.adminEmail, "SenhaAdmin#Hub1");
        ler("/api/v1/usuarios/" + b.adminId, adminA).andExpect(status().isNotFound());
        enviar(put("/api/v1/usuarios/" + b.adminId), adminA, """
                {"nome":"Tomado","email":"%s","administrador":false,
                 "acessos":[{"sistema":"%s","perfil":"EQUIPE_EVENTO"}]}""".formatted(b.adminEmail, GESTAO))
                .andExpect(status().isNotFound());
        ler("/api/v1/usuarios?termo=" + b.slug, adminA).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", empty()));
    }

    // ------------------------------------------------------------------

    private record Empresa(long id, String slug, long adminId, String adminEmail) {
    }

    private Empresa novaEmpresa() throws Exception {
        String slug = "usu-" + UUID.randomUUID().toString().substring(0, 8);
        long id = id(enviar(post("/api/v1/master/empresas"), master, """
                {"nome":"Empresa %s","nomeExibicao":"Empresa %s","slug":"%s"}""".formatted(slug, slug, slug))
                .andExpect(status().isCreated()));
        String email = "admin@" + slug + ".local";
        long admin = id(enviar(post("/api/v1/master/empresas/" + id + "/administradores"), master, """
                {"nome":"Admin","email":"%s","senha":"SenhaAdmin#Hub1"}""".formatted(email))
                .andExpect(status().isCreated()));
        return new Empresa(id, slug, admin, email);
    }

    private ResultActions login(String email, String senha) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"senha\":\"%s\"}".formatted(email, senha)));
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
