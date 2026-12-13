package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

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

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthEscopoIntegrationTest {

    private static final String ADMIN_EMAIL = "admin@teste.local";
    private static final String ADMIN_SENHA = "SenhaAdminTeste#1";
    private static final String GESTOR_EMAIL = "gestor.ceilandia@teste.local";
    private static final String INATIVO_EMAIL = "inativo@teste.local";
    private static final String SENHA = "Senha#Gestor1";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Unidade ceilandia;
    private Unidade taguatinga;

    @BeforeEach
    void preparar() {
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        Unidade sede = unidadeRepository.findAll().stream().filter(u -> u.getTipo() == TipoUnidade.SEDE).findFirst()
                .orElseThrow();
        taguatinga = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Taguatinga")).findFirst()
                .orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setNome("Taguatinga");
                    u.setTipo(TipoUnidade.SUBSECAO);
                    u.setCidade("Taguatinga");
                    u.setUnidadePai(sede);
                    return unidadeRepository.save(u);
                });
        criarUsuario(GESTOR_EMAIL, true);
        criarUsuario(INATIVO_EMAIL, false);
    }

    private void criarUsuario(String email, boolean ativo) {
        if (usuarioRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        Usuario u = new Usuario();
        u.setEmpresa(EmpresasTeste.oabdf());
        u.setNome("Usuário " + email);
        u.setEmail(email);
        u.setSenhaHash(passwordEncoder.encode(SENHA));
        u.setPerfil(Perfil.GESTOR);
        u.setAtivo(ativo);
        u.setUnidades(Set.of(ceilandia));
        usuarioRepository.save(u);
    }

    private String loginJson(String email, String senha) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String token(String email, String senha) throws Exception {
        return JsonPath.read(loginJson(email, senha), "$.accessToken");
    }

    @Test
    void adminFazLoginEVeTodasAsUnidades() throws Exception {
        String token = token(ADMIN_EMAIL, ADMIN_SENHA);
        mvc.perform(get("/api/v1/unidades").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements", greaterThanOrEqualTo(3)));
        mvc.perform(get("/api/v1/unidades/" + taguatinga.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void loginComSenhaErradaRetorna401() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + ADMIN_EMAIL + "\",\"senha\":\"errada\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo", is("CREDENCIAIS_INVALIDAS")));
    }

    @Test
    void usuarioInativoNaoFazLogin() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + INATIVO_EMAIL + "\",\"senha\":\"" + SENHA + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginComCamposInvalidosRetornaErroDeValidacao() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"nao-e-email\",\"senha\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo", is("VALIDACAO")))
                .andExpect(jsonPath("$.campos.length()", is(2)));
    }

    @Test
    void semTokenRetorna401() throws Exception {
        mvc.perform(get("/api/v1/unidades"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo", is("NAO_AUTENTICADO")));
    }

    @Test
    void gestorVeApenasSuaUnidade() throws Exception {
        String token = token(GESTOR_EMAIL, SENHA);
        mvc.perform(get("/api/v1/unidades").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements", is(1)))
                .andExpect(jsonPath("$.content[*].nome", everyItem(is("Ceilândia"))));
        mvc.perform(get("/api/v1/unidades/" + ceilandia.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void gestorNaoAcessaOutraUnidade() throws Exception {
        String token = token(GESTOR_EMAIL, SENHA);
        mvc.perform(get("/api/v1/unidades/" + taguatinga.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("ACESSO_NEGADO")));
    }

    @Test
    void refreshTokenGeraNovoAccessToken() throws Exception {
        String json = loginJson(GESTOR_EMAIL, SENHA);
        String refresh = JsonPath.read(json, "$.refreshToken");
        String access = JsonPath.read(json, "$.accessToken");

        String novo = mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + JsonPath.read(novo, "$.accessToken")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is(GESTOR_EMAIL)))
                .andExpect(jsonPath("$.unidades[0].nome", is("Ceilândia")));

        // access token nao pode ser usado como refresh token
        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + access + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenNaoServeComoBearer() throws Exception {
        String refresh = JsonPath.read(loginJson(GESTOR_EMAIL, SENHA), "$.refreshToken");
        mvc.perform(get("/api/v1/unidades").header("Authorization", "Bearer " + refresh))
                .andExpect(status().isUnauthorized());
    }
}
