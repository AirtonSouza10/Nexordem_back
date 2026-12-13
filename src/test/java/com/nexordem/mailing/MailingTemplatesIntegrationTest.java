package com.nexordem.mailing;

import com.nexordem.EmpresasTeste;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import org.springframework.mock.web.MockMultipartFile;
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
class MailingTemplatesIntegrationTest {

    private static final String SENHA = "Senha#Mailing1";
    private static final String GESTOR = "gestor.mailing@teste.local";
    private static final String MARKETING = "marketing.mailing@teste.local";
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

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidade("Ceilândia");
        sede = unidade("OAB/DF - Sede");
        usuario(GESTOR, Perfil.GESTOR);
        usuario(MARKETING, Perfil.MARKETING);
        gestor = token(GESTOR);
        marketing = token(MARKETING);
    }

    @Test
    void galeriaComTemplatesDeFabricaProtegidos() throws Exception {
        Long u = ceilandia.getId();
        String lista = obter(API + "/templates?unidadeId=" + u, marketing).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.sistema == true)]", hasSize(greaterThanOrEqualTo(6))))
                .andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(lista, "$[?(@.sistema == true)].id");
        Long fabrica = ids.get(0).longValue();
        String miniatura = JsonPath.read(lista, "$[0].thumbnailUrl");
        mvc.perform(get(miniatura.substring(miniatura.indexOf("/api/v1/")))).andExpect(status().isOk());
        obter(API + "/templates?unidadeId=" + u + "&categoria=COMUNICADO", marketing)
                .andExpect(jsonPath("$[*].categoria", everyItem(is("COMUNICADO"))));

        // conteudo de fabrica: MJML com as imagens no endereco publico
        String t = obter(API + "/templates/" + fabrica, marketing).andExpect(status().isOk())
                .andExpect(jsonPath("$.mjml", containsString("nx-rodape")))
                .andExpect(jsonPath("$.podeEditar", is(false)))
                .andReturn().getResponse().getContentAsString();
        String html = JsonPath.read(t, "$.htmlCompilado");
        org.assertj.core.api.Assertions.assertThat(html).doesNotContain("__IMAGENS__");

        // nao altera, nao arquiva, nao exclui; duplica
        enviar(put(API + "/templates/" + fabrica), gestor, corpo(null, "X", "{}")).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("TEMPLATE_SISTEMA")));
        mvc.perform(delete(API + "/templates/" + fabrica).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isUnprocessableEntity());
        enviar(post(API + "/templates/" + fabrica + "/duplicar"), marketing, "{\"unidadeId\":" + u + "}")
                .andExpect(status().isForbidden());
        enviar(post(API + "/templates/" + fabrica + "/duplicar"), gestor, "{\"unidadeId\":" + u + "}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.sistema", is(false)))
                .andExpect(jsonPath("$.unidadeId", is(u.intValue())))
                .andExpect(jsonPath("$.nome", containsString("(cópia)")))
                .andExpect(jsonPath("$.mjml", containsString("nx-rodape")))
                .andExpect(jsonPath("$.podeEditar", is(true)));
        // global so o SUPER_ADMIN cria
        enviar(post(API + "/templates"), gestor, corpo(null, "Global", "{\"a\":1}")).andExpect(status().isForbidden());
    }

    @Test
    void templateDaUnidadeComVersoesArquivoEMiniatura() throws Exception {
        Long u = ceilandia.getId();
        String s = sufixo();
        enviar(post(API + "/templates"), marketing, corpo(u, "Mkt " + s, "{\"v\":1}")).andExpect(status().isForbidden());
        String criado = enviar(post(API + "/templates"), gestor, corpo(u, "Meu " + s, "{\"v\":1}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.versao", is(1)))
                .andExpect(jsonPath("$.conteudoJson.v", is(1)))
                .andExpect(jsonPath("$.htmlCompilado", not(containsString("<script"))))
                .andReturn().getResponse().getContentAsString();
        Long id = ((Number) JsonPath.read(criado, "$.id")).longValue();

        // duas alteracoes de conteudo = duas versoes guardadas; so propriedades nao cria versao
        enviar(put(API + "/templates/" + id), gestor, corpo(u, "Meu " + s, "{\"v\":2}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.versao", is(2)));
        enviar(put(API + "/templates/" + id), gestor, corpo(u, "Meu " + s, "{\"v\":3}")).andExpect(jsonPath("$.versao", is(3)));
        enviar(put(API + "/templates/" + id), gestor, corpo(u, "Renomeado " + s, "{\"v\":3}"))
                .andExpect(jsonPath("$.versao", is(3))).andExpect(jsonPath("$.nome", is("Renomeado " + s)));
        obter(API + "/templates/" + id + "/versoes", marketing).andExpect(jsonPath("$[*].versao", contains(2, 1)));
        obter(API + "/templates/" + id + "/versoes/1", marketing).andExpect(jsonPath("$.conteudoJson.v", is(1)));
        enviar(post(API + "/templates/" + id + "/versoes/1/restaurar"), gestor, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.conteudoJson.v", is(1))).andExpect(jsonPath("$.versao", is(4)));

        // miniatura
        mvc.perform(multipart(API + "/templates/" + id + "/miniatura").file(new MockMultipartFile("arquivo", "m.png",
                "image/png", EditorEmailRegrasTest.png(new java.awt.image.BufferedImage(30, 40,
                        java.awt.image.BufferedImage.TYPE_INT_RGB)))).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.thumbnailUrl", containsString("/publico/arquivos/")));

        // arquivar some da galeria
        enviar(post(API + "/templates/" + id + "/arquivar"), gestor, "").andExpect(jsonPath("$.ativo", is(false)));
        obter(API + "/templates?unidadeId=" + u, gestor).andExpect(jsonPath("$[*].id", not(hasItem(id.intValue()))));
        obter(API + "/templates?unidadeId=" + u + "&arquivados=true", gestor)
                .andExpect(jsonPath("$[*].id", hasItem(id.intValue())));

        // outra unidade nao ve
        obter(API + "/templates?unidadeId=" + sede.getId(), gestor).andExpect(status().isForbidden());
        Long daSede = ((Number) JsonPath.read(enviar(post(API + "/templates"), token("admin"),
                corpo(sede.getId(), "Sede " + s, "{\"v\":1}")).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString(), "$.id")).longValue();
        obter(API + "/templates/" + daSede, gestor).andExpect(status().isForbidden());

        mvc.perform(delete(API + "/templates/" + id).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isNoContent());
    }

    private String corpo(Long unidade, String nome, String conteudo) {
        return """
                {"unidadeId":%s,"nome":"%s","categoria":"NEWSLETTER","modoEdicao":"CONTEUDO_APENAS",
                 "assunto":"Oi {{contato.primeiroNome}}","conteudoJson":%s,
                 "html":"<html><body><p>Oi</p><script>x()</script><a href='{{link.descadastro}}'>Sair</a></body></html>"}"""
                .formatted(unidade, nome, conteudo);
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
