package com.nexordem.mailing;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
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
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MailingEditorIntegrationTest {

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
    private JdbcTemplate jdbc;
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
    void bibliotecaDeMidiasOtimizaListaEExclui() throws Exception {
        BufferedImage img = new BufferedImage(2000, 1000, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, 2000, 1000);
        g.dispose();
        String nome = "banner-" + sufixo() + ".png";
        MockMultipartFile arquivo = new MockMultipartFile("arquivo", nome, "image/png", EditorEmailRegrasTest.png(img));
        String r = mvc.perform(multipart(API + "/midias").file(arquivo).param("unidadeId", ceilandia.getId().toString())
                .header("Authorization", "Bearer " + marketing)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.largura", is(1200))).andExpect(jsonPath("$.altura", is(600)))
                .andExpect(jsonPath("$.tipo", is("image/jpeg")))
                .andExpect(jsonPath("$.nomeArquivo", is(nome.replace(".png", ".jpg"))))
                .andExpect(jsonPath("$.url", containsString("/api/v1/publico/arquivos/")))
                .andReturn().getResponse().getContentAsString();
        Long id = ((Number) JsonPath.read(r, "$.id")).longValue();
        String url = JsonPath.read(r, "$.url");
        String caminho = url.substring(url.indexOf("/api/v1/publico/"));

        // URL publica, sem login
        mvc.perform(get(caminho)).andExpect(status().isOk());
        obter(API + "/midias?unidadeId=" + ceilandia.getId() + "&termo=" + nome.substring(0, 12), gestor)
                .andExpect(jsonPath("$.content[*].id", hasItem(id.intValue())));
        // outra unidade nao ve
        obter(API + "/midias?unidadeId=" + sede.getId(), gestor).andExpect(status().isForbidden());
        // arquivo que nao e imagem
        mvc.perform(multipart(API + "/midias").file(new MockMultipartFile("arquivo", "x.png", "image/png",
                "texto".getBytes())).param("unidadeId", ceilandia.getId().toString())
                .header("Authorization", "Bearer " + gestor)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("TIPO_ARQUIVO_INVALIDO")));

        mvc.perform(delete(API + "/midias/" + id).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isNoContent());
        obter(API + "/midias?unidadeId=" + ceilandia.getId(), gestor)
                .andExpect(jsonPath("$.content[*].id", not(hasItem(id.intValue()))));
        // continua servida (e-mails ja enviados apontam para ela)
        mvc.perform(get(caminho)).andExpect(status().isOk());
    }

    @Test
    void variaveisPreviaChecagensETeste() throws Exception {
        String sufixo = sufixo();
        Long cat = categoria(gestor, ceilandia.getId(), "Família " + sufixo, null);
        Long ana = contato(gestor, ceilandia.getId(), cat, "Ana <b>Lima</b>", "ana." + sufixo + "@exemplo.com");

        // variaveis: padrao + campos extras usados na unidade (o contato tem "oab")
        obter(API + "/editor/variaveis?unidadeId=" + ceilandia.getId(), marketing)
                .andExpect(jsonPath("$[*].nome", hasItem("contato.primeiroNome")))
                .andExpect(jsonPath("$[*].nome", hasItem("contato.oab")))
                .andExpect(jsonPath("$[*].nome", hasItem("link.descadastro")));

        String html = """
                <!doctype html><html><head><style>.a{color:red}</style></head><body>
                <p>Olá, {{contato.primeiroNome | "colega"}} ({{contato.oab}}) de {{categoria.nome}}</p>
                <script>alert(1)</script><a href="%7B%7Blink.descadastro%7D%7D">Descadastrar</a></body></html>""";
        String previa = json.writeValueAsString(Map.of("unidadeId", ceilandia.getId(), "assunto",
                "Novidades para {{contato.primeiroNome}}", "preHeader", "Resumo do mês", "html", html, "contatoId", ana));
        enviar(post(API + "/editor/previa"), marketing, previa).andExpect(status().isOk())
                .andExpect(jsonPath("$.assunto", is("Novidades para Ana")))
                .andExpect(jsonPath("$.html", containsString("Olá, Ana (123) de Família " + sufixo)))
                .andExpect(jsonPath("$.html", containsString("Resumo do mês")))
                .andExpect(jsonPath("$.html", containsString("/m/descadastro/")))
                .andExpect(jsonPath("$.html", not(containsString("<script"))))
                .andExpect(jsonPath("$.dadosDe", containsString("ana." + sufixo)));
        // sem contato: dados de exemplo
        enviar(post(API + "/editor/previa"), marketing, json.writeValueAsString(Map.of("unidadeId", ceilandia.getId(),
                "assunto", "Oi", "html", html))).andExpect(jsonPath("$.dadosDe", is("Dados de exemplo")))
                .andExpect(jsonPath("$.html", containsString("Olá, Maria")));
        // contato de outra unidade nao pode ser usado
        Long catSede = categoria(token("admin"), sede.getId(), "Imprensa " + sufixo, null);
        Long deFora = contato(token("admin"), sede.getId(), catSede, "Fora", "fora." + sufixo + "@exemplo.com");
        enviar(post(API + "/editor/previa"), gestor, json.writeValueAsString(Map.of("unidadeId", ceilandia.getId(),
                "assunto", "Oi", "html", html, "contatoId", deFora))).andExpect(status().isNotFound());

        // checagens
        enviar(post(API + "/editor/verificar"), gestor, json.writeValueAsString(Map.of("unidadeId", ceilandia.getId(),
                "assunto", "", "html", "<p>sem rodapé</p>"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.podeEnviar", is(false)))
                .andExpect(jsonPath("$.itens[*].codigo", hasItem("SEM_DESCADASTRO")))
                .andExpect(jsonPath("$.itens[*].codigo", hasItem("ASSUNTO_VAZIO")));

        // teste: ate 5 e-mails, entra na fila com a unidade e o assunto marcado
        String dest = "teste." + sufixo + "@exemplo.com";
        enviar(post(API + "/editor/teste"), marketing, json.writeValueAsString(Map.of("unidadeId", ceilandia.getId(),
                "assunto", "Novidades para {{contato.primeiroNome}}", "html", html, "contatoId", ana, "emails",
                List.of(dest, " " + dest.toUpperCase()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enviadosPara", is(List.of(dest))))
                .andExpect(jsonPath("$.verificacao.podeEnviar", is(true)));
        Map<String, Object> msg = jdbc.queryForMap(
                "select finalidade, unidade_id, assunto, corpo_html from email_mensagem where destinatario = ?", dest);
        assertThat(msg.get("finalidade")).isEqualTo("MAILING");
        assertThat(((Number) msg.get("unidade_id")).longValue()).isEqualTo(ceilandia.getId());
        assertThat(msg.get("assunto")).isEqualTo("[Teste] Novidades para Ana");
        assertThat((String) msg.get("corpo_html")).contains("Olá, Ana").doesNotContain("<script");

        enviar(post(API + "/editor/teste"), gestor, json.writeValueAsString(Map.of("unidadeId", ceilandia.getId(),
                "assunto", "x", "html", html, "emails", List.of("a@x.com", "b@x.com", "c@x.com", "d@x.com",
                        "e@x.com", "f@x.com")))).andExpect(status().isBadRequest());
        enviar(post(API + "/editor/teste"), gestor, json.writeValueAsString(Map.of("unidadeId", ceilandia.getId(),
                "assunto", "x", "html", html, "emails", List.of("invalido@")))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("EMAIL_INVALIDO")));
        // outra unidade
        enviar(post(API + "/editor/teste"), gestor, json.writeValueAsString(Map.of("unidadeId", sede.getId(),
                "assunto", "x", "html", html, "emails", List.of("a@x.com")))).andExpect(status().isForbidden());
    }

    private Long categoria(String token, Long unidade, String nome, String cor) throws Exception {
        String json = enviar(post(API + "/categorias"), token, "{\"unidadeId\":%d,\"nome\":\"%s\"%s}".formatted(unidade,
                nome, cor == null ? "" : ",\"cor\":\"" + cor + "\"")).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private Long contato(String token, Long unidade, Long categoria, String nome, String email) throws Exception {
        String json = enviar(post(API + "/contatos"), token, contatoJson(unidade, categoria, nome, email))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private static String contatoJson(Long unidade, Long categoria, String nome, String email) {
        return """
                {"unidadeId":%d,"categoriaId":%s,"nome":"%s","email":"%s","baseLegalLgpd":"LEGITIMO_INTERESSE",
                 "camposExtras":{"oab":"123"}}""".formatted(unidade, categoria, nome, email);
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
