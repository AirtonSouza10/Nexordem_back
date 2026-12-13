package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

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
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PreferenciasUsuarioIntegrationTest {

    private static final String EMAIL = "gestor.preferencias@teste.local";
    private static final String SENHA = "Senha#Gestor1";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void gestorSalvaPreferenciaDaSidebarEElaVoltaNoLogin() throws Exception {
        criarGestor();
        String token = token();

        mvc.perform(get("/api/v1/usuarios/me/preferencias").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sidebarRecolhida").value(false))
                .andExpect(jsonPath("$.tema").value("CLARO"));

        mvc.perform(patch("/api/v1/usuarios/me/preferencias").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"sidebarRecolhida\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sidebarRecolhida").value(true))
                .andExpect(jsonPath("$.tema").value("CLARO"));

        // campo omitido mantem o valor salvo
        mvc.perform(patch("/api/v1/usuarios/me/preferencias").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"tema\":\"ESCURO\"}"))
                .andExpect(jsonPath("$.sidebarRecolhida").value(true))
                .andExpect(jsonPath("$.tema").value("ESCURO"));

        // vale em outro "navegador": novo login ja traz a preferencia
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + EMAIL + "\",\"senha\":\"" + SENHA + "\"}"))
                .andExpect(jsonPath("$.usuario.preferencias.sidebarRecolhida").value(true));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.preferencias.tema").value("ESCURO"));
    }

    @Test
    void temaInvalidoERecusado() throws Exception {
        criarGestor();
        mvc.perform(patch("/api/v1/usuarios/me/preferencias").header("Authorization", "Bearer " + token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"tema\":\"ROXO\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void semLoginNaoAcessa() throws Exception {
        mvc.perform(patch("/api/v1/usuarios/me/preferencias").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sidebarRecolhida\":true}"))
                .andExpect(status().is4xxClientError());
    }

    private void criarGestor() {
        if (usuarioRepository.existsByEmailIgnoreCase(EMAIL)) {
            return;
        }
        Usuario u = new Usuario();
        u.setEmpresa(EmpresasTeste.oabdf());
        u.setNome("Gestor Preferências");
        u.setEmail(EMAIL);
        u.setSenhaHash(passwordEncoder.encode(SENHA));
        u.setPerfil(Perfil.GESTOR);
        u.setUnidades(Set.of(unidadeRepository.findAll().getFirst()));
        usuarioRepository.save(u);
    }

    private String token() throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + EMAIL + "\",\"senha\":\"" + SENHA + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }
}
