package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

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
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.utils.CpfUtilsTest;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditoriaIntegrationTest {

    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime() % 100_000_000L + 800_000_000L);
    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR = "gestor.f7@teste.local";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private String admin;
    private String gestor;

    @BeforeEach
    void preparar() throws Exception {
        Unidade sede = unidadeRepository.findAll().stream().filter(u -> u.getTipo() == TipoUnidade.SEDE).findFirst()
                .orElseThrow();
        if (!usuarioRepository.existsByEmailIgnoreCase(GESTOR)) {
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome("Gestor F7");
            u.setEmail(GESTOR);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(sede));
            usuarioRepository.save(u);
        }
        admin = token("admin@teste.local", "SenhaAdminTeste#1");
        gestor = token(GESTOR, SENHA);
    }

    @Test
    void registraCriacaoEEdicaoComQuemFezEOQueMudou() throws Exception {
        String nome = "Auditada " + UUID.randomUUID().toString().substring(0, 6);
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());
        String json = enviar(post("/api/v1/pessoas"), gestor,
                "{\"nomeCompleto\":\"" + nome + "\",\"cpf\":\"" + cpf + "\",\"tipo\":\"ESTUDANTE\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long id = ((Number) JsonPath.read(json, "$.id")).longValue();
        enviar(put("/api/v1/pessoas/" + id), gestor,
                "{\"nomeCompleto\":\"" + nome + " Silva\",\"cpf\":\"" + cpf + "\",\"tipo\":\"ESTUDANTE\"}")
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/auditoria").param("entidade", "Pessoa").param("entidadeId", id.toString())
                .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()", is(2)))
                // mais recente primeiro
                .andExpect(jsonPath("$.content[0].acao", is("EDICAO")))
                .andExpect(jsonPath("$.content[0].usuarioNome", is("Gestor F7")))
                .andExpect(jsonPath("$.content[0].dadosAntes.nomeCompleto", is(nome)))
                .andExpect(jsonPath("$.content[0].dadosDepois.nomeCompleto", is(nome + " Silva")))
                .andExpect(jsonPath("$.content[1].acao", is("CRIACAO")));

        mvc.perform(get("/api/v1/auditoria/entidades").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasItem("Pessoa")));
    }

    @Test
    void somenteSuperAdminConsultaAAuditoria() throws Exception {
        mvc.perform(get("/api/v1/auditoria").header("Authorization", "Bearer " + gestor))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auditoria")).andExpect(status().isUnauthorized());
    }

    private String token(String email, String senha) throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }

    private ResultActions enviar(MockHttpServletRequestBuilder req, String token, String json) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
