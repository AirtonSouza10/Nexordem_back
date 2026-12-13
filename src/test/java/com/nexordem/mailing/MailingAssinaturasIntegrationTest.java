package com.nexordem.mailing;

import com.nexordem.EmpresasTeste;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MailingAssinaturasIntegrationTest {

    private static final String SENHA = "Senha#Mailing1";
    private static final String GESTOR = "gestor.mailing@teste.local";
    private static final String MARKETING = "marketing.mailing@teste.local";
    private static final String MARKETING2 = "marketing2.mailing@teste.local";
    private static final String API = "/api/v1/mailing";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ObjectMapper json;

    private Unidade ceilandia;
    private Unidade sede;
    private String gestor;
    private String marketing;
    private String marketing2;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidade("Ceilândia");
        sede = unidade("OAB/DF - Sede");
        usuario(GESTOR, Perfil.GESTOR);
        usuario(MARKETING, Perfil.MARKETING);
        usuario(MARKETING2, Perfil.MARKETING);
        gestor = token(GESTOR);
        marketing = token(MARKETING);
        marketing2 = token(MARKETING2);
    }

    @Test
    void pessoaisEDaUnidadeComPadraoUnicoEEscopo() throws Exception {
        String s = sufixo();
        Long u = ceilandia.getId();
        // pessoal do marketing, padrao
        Long p1 = criar(marketing, u, "Minha " + s, false, true, "Ana " + s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.daUnidade", is(false))).andExpect(jsonPath("$.podeEditar", is(true)))
                .andExpect(jsonPath("$.html", containsString("Ana " + s)))
                .andExpect(jsonPath("$.conteudo.cargo", is("Presidente"))).andReturn().id();
        // segunda pessoal padrao tira a marca da primeira
        Long p2 = criar(marketing, u, "Outra " + s, false, true, "Ana B " + s).andExpect(status().isCreated())
                .andReturn().id();
        obter(API + "/assinaturas/" + p1, marketing).andExpect(jsonPath("$.padrao", is(false)));
        obter(API + "/assinaturas/" + p2, marketing).andExpect(jsonPath("$.padrao", is(true)));
        // e de volta, alterando a primeira
        enviar(put(API + "/assinaturas/" + p1), marketing, corpo(u, "Minha " + s, false, true, "Ana " + s))
                .andExpect(status().isOk()).andExpect(jsonPath("$.padrao", is(true)));
        obter(API + "/assinaturas/" + p2, marketing).andExpect(jsonPath("$.padrao", is(false)));

        // marketing nao cria assinatura da unidade; gestor cria
        criar(marketing, u, "Unidade " + s, true, true, "Ceilândia").andExpect(status().isForbidden());
        Long un = criar(gestor, u, "Unidade " + s, true, true, "Ceilândia " + s).andExpect(status().isCreated())
                .andReturn().id();

        // o marketing ve as suas e a da unidade (sem poder editar esta); o outro usuario nao ve as pessoais
        obter(API + "/assinaturas?unidadeId=" + u, marketing)
                .andExpect(jsonPath("$[*].id", hasItems(p1.intValue(), p2.intValue(), un.intValue())))
                .andExpect(jsonPath("$[?(@.id == " + un + ")].podeEditar", contains(false)));
        obter(API + "/assinaturas?unidadeId=" + u, marketing2)
                .andExpect(jsonPath("$[*].id", hasItem(un.intValue())))
                .andExpect(jsonPath("$[*].id", not(hasItem(p1.intValue()))));
        obter(API + "/assinaturas/" + p1, marketing2).andExpect(status().isNotFound());
        enviar(put(API + "/assinaturas/" + un), marketing, corpo(u, "X", true, false, "X"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(API + "/assinaturas/" + p1).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isNotFound());

        // alterar: o html e refeito; nao muda de pessoal para unidade
        enviar(put(API + "/assinaturas/" + p2), marketing, corpo(u, "Outra " + s, false, true, "Beatriz " + s))
                .andExpect(status().isOk()).andExpect(jsonPath("$.html", containsString("Beatriz " + s)));
        enviar(put(API + "/assinaturas/" + p2), marketing, corpo(u, "Outra " + s, true, true, "Beatriz"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("ESCOPO_IMUTAVEL")));

        // outra unidade
        criar(gestor, sede.getId(), "Sede " + s, false, false, "Ana").andExpect(status().isForbidden());

        // link perigoso
        String ruim = json.writeValueAsString(Map.of("unidadeId", u, "nome", "Ruim", "daUnidade", false, "padrao",
                false, "conteudo", Map.of("nome", "Ana", "fotoUrl", "javascript:alert(1)")));
        enviar(post(API + "/assinaturas"), marketing, ruim).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("URL_INVALIDA")));

        mvc.perform(delete(API + "/assinaturas/" + p1).header("Authorization", "Bearer " + marketing))
                .andExpect(status().isNoContent());
        obter(API + "/assinaturas/" + p1, marketing).andExpect(status().isNotFound());
    }

    @Test
    void previaComLogoDaUnidadeEMarcaDoEditor() throws Exception {
        Long u = ceilandia.getId();
        enviar(post(API + "/assinaturas/previa"), marketing, json.writeValueAsString(Map.of("unidadeId", u,
                "conteudo", Map.of("nome", "Ana", "usarLogoUnidade", true, "layout", "VERTICAL"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.html", containsString("data-nx-logo")));
        obter(API + "/editor/marca?unidadeId=" + u, marketing).andExpect(status().isOk())
                .andExpect(jsonPath("$.logoUrl", startsWith("http")))
                .andExpect(jsonPath("$.unidadeNome", is("Ceilândia")));
        obter(API + "/editor/marca?unidadeId=" + sede.getId(), marketing).andExpect(status().isForbidden());
    }

    private record Criado(ResultActions r) {
        Criado andExpect(ResultMatcher m) throws Exception {
            r.andExpect(m);
            return this;
        }

        Long id() throws Exception {
            return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        }

        Criado andReturn() {
            return this;
        }
    }

    private Criado criar(String token, Long unidade, String nome, boolean daUnidade, boolean padrao, String pessoa)
            throws Exception {
        return new Criado(enviar(post(API + "/assinaturas"), token, corpo(unidade, nome, daUnidade, padrao, pessoa)));
    }

    private String corpo(Long unidade, String nome, boolean daUnidade, boolean padrao, String pessoa) {
        return json.writeValueAsString(Map.of("unidadeId", unidade, "nome", nome, "daUnidade", daUnidade, "padrao",
                padrao, "conteudo", Map.of("nome", pessoa, "cargo", "Presidente", "email", "ana@oab.org.br",
                        "redes", List.of(Map.of("rede", "instagram", "url", "https://instagram.com/oab")))));
    }

    private static String sufixo() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private Unidade unidade(String nome) {
        return unidadeRepository.findAll().stream().filter(u -> u.getNome().equals(nome)).findFirst().orElseThrow();
    }

    private void usuario(String email, Perfil perfil) {
        if (!usuarioRepository.existsByEmailIgnoreCase(email)) {
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome(email);
            u.setEmail(email);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(perfil);
            u.setUnidades(Set.of(ceilandia));
            usuarioRepository.save(u);
        }
    }

    private String token(String email) throws Exception {
        boolean admin = "admin".equals(email);
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + (admin ? "admin@teste.local" : email) + "\",\"senha\":\""
                        + (admin ? "SenhaAdminTeste#1" : SENHA) + "\"}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }

    private ResultActions enviar(MockHttpServletRequestBuilder req, String token, String json) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions obter(String url, String token) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + token));
    }
}
