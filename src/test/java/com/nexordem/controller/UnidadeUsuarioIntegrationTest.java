package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.AuditoriaRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UnidadeUsuarioIntegrationTest {

    private static final String ADMIN_EMAIL = "admin@teste.local";
    private static final String ADMIN_SENHA = "SenhaAdminTeste#1";
    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR_SEDE = "gestor.sede@teste.local";
    private static final String GESTOR_CEILANDIA = "gestor.ceilandia2@teste.local";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private AuditoriaRepository auditoriaRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Unidade sede;
    private Unidade ceilandia;

    @BeforeEach
    void preparar() {
        sede = unidadeRepository.findAll().stream()
                .filter(u -> u.getTipo() == TipoUnidade.SEDE && u.getNome().equals("OAB/DF - Sede")).findFirst()
                .orElseThrow();
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        criarGestor(GESTOR_SEDE, sede);
        criarGestor(GESTOR_CEILANDIA, ceilandia);
    }

    private void criarGestor(String email, Unidade unidade) {
        if (usuarioRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        Usuario u = new Usuario();
        u.setEmpresa(EmpresasTeste.oabdf());
        u.setNome("Gestor " + email);
        u.setEmail(email);
        u.setSenhaHash(passwordEncoder.encode(SENHA));
        u.setPerfil(Perfil.GESTOR);
        u.setUnidades(Set.of(unidade));
        usuarioRepository.save(u);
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

    private static String nomeUnico(String prefixo) {
        return prefixo + " " + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String unidadeJson(String nome, String tipo, Long paiId) {
        return "{\"nome\":\"" + nome + "\",\"tipo\":\"" + tipo + "\",\"cidade\":\"Brasília\",\"uf\":\"DF\""
                + (paiId == null ? "" : ",\"unidadePaiId\":" + paiId) + "}";
    }

    // ---------------- Unidades ----------------

    @Test
    void adminCriaSubsecaoERegistraAuditoria() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        String nome = nomeUnico("Gama");
        String json = enviar(post("/api/v1/unidades"), admin, unidadeJson(nome, "SUBSECAO", sede.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unidadePaiNome", is("OAB/DF - Sede")))
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(json, "$.id");

        assertThat(auditoriaRepository.findByEntidadeAndEntidadeIdOrderByIdAsc("Unidade", id.longValue()))
                .hasSize(1)
                .first()
                .satisfies(a -> assertThat(a.getDadosDepois()).contains(nome));

        // nome + tipo duplicado
        enviar(post("/api/v1/unidades"), admin, unidadeJson(nome, "SUBSECAO", sede.getId()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("UNIDADE_DUPLICADA")));
    }

    @Test
    void subsecaoExigeSedeComoPai() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        enviar(post("/api/v1/unidades"), admin, unidadeJson(nomeUnico("Sem pai"), "SUBSECAO", null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("SUBSECAO_SEM_PAI")));
        enviar(post("/api/v1/unidades"), admin, unidadeJson(nomeUnico("Pai errado"), "SUBSECAO", ceilandia.getId()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("PAI_INVALIDO")));
    }

    @Test
    void validacaoDeCamposObrigatorios() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        enviar(post("/api/v1/unidades"), admin, "{\"nome\":\"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[*].campo", hasItem("nome")))
                .andExpect(jsonPath("$.campos[*].campo", hasItem("tipo")));
    }

    @Test
    void gestorDaSedeCriaEditaEVeSubsecao() throws Exception {
        String gestor = token(GESTOR_SEDE, SENHA);
        String nome = nomeUnico("Taguatinga");
        String json = enviar(post("/api/v1/unidades"), gestor, unidadeJson(nome, "SUBSECAO", sede.getId()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(json, "$.id");

        enviar(put("/api/v1/unidades/" + id), gestor, unidadeJson(nome + " II", "SUBSECAO", sede.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome", is(nome + " II")));

        mvc.perform(get("/api/v1/unidades").param("size", "200").header("Authorization", "Bearer " + gestor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].nome", hasItem(nome + " II")))
                .andExpect(jsonPath("$.content[*].nome", hasItem("Ceilândia")));
    }

    @Test
    void gestorDaSedeNaoCriaSede() throws Exception {
        String gestor = token(GESTOR_SEDE, SENHA);
        enviar(post("/api/v1/unidades"), gestor, unidadeJson(nomeUnico("Outra sede"), "SEDE", null))
                .andExpect(status().isForbidden());
    }

    @Test
    void gestorDeSubsecaoNaoCriaNemEditaUnidades() throws Exception {
        String gestor = token(GESTOR_CEILANDIA, SENHA);
        enviar(post("/api/v1/unidades"), gestor, unidadeJson(nomeUnico("Sobradinho"), "SUBSECAO", sede.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("ACESSO_NEGADO")));
        enviar(put("/api/v1/unidades/" + ceilandia.getId()), gestor,
                unidadeJson("Ceilândia", "SUBSECAO", sede.getId()))
                .andExpect(status().isForbidden());
        // e nao enxerga a sede
        mvc.perform(get("/api/v1/unidades/" + sede.getId()).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isForbidden());
    }

    @Test
    void naoInativaSedeComSubsecoesAtivas() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        enviar(patch("/api/v1/unidades/" + sede.getId() + "/status"), admin, "{\"ativo\":false}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("SEDE_COM_SUBSECOES")));
    }

    @Test
    void inativaEReativaSubsecao() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        String json = enviar(post("/api/v1/unidades"), admin, unidadeJson(nomeUnico("Samambaia"), "SUBSECAO", sede.getId()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(json, "$.id");
        enviar(patch("/api/v1/unidades/" + id + "/status"), admin, "{\"ativo\":false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.ativo", is(false)));
        enviar(patch("/api/v1/unidades/" + id + "/status"), admin, "{\"ativo\":true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.ativo", is(true)));
    }

    // ---------------- Usuarios ----------------

    @Test
    void adminCriaGestorQueLogaEVeSoSuaUnidade() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        String email = "novo." + UUID.randomUUID().toString().substring(0, 6) + "@teste.local";
        enviar(post("/api/v1/usuarios"), admin, "{\"nome\":\"Novo Gestor\",\"email\":\"" + email
                + "\",\"senha\":\"SenhaForte1\",\"perfil\":\"GESTOR\",\"unidadeIds\":[" + ceilandia.getId() + "]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unidades[0].nome", is("Ceilândia")))
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(jsonPath("$.senhaHash").doesNotExist());

        String gestor = token(email, "SenhaForte1");
        mvc.perform(get("/api/v1/unidades").header("Authorization", "Bearer " + gestor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements", is(1)));
    }

    @Test
    void gestorPrecisaDeUnidadeEEmailUnico() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        enviar(post("/api/v1/usuarios"), admin,
                "{\"nome\":\"Sem unidade\",\"email\":\"sem.unidade@teste.local\",\"senha\":\"SenhaForte1\",\"perfil\":\"GESTOR\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("UNIDADE_OBRIGATORIA")));
        enviar(post("/api/v1/usuarios"), admin, "{\"nome\":\"Duplicado\",\"email\":\"" + GESTOR_SEDE.toUpperCase()
                + "\",\"senha\":\"SenhaForte1\",\"perfil\":\"GESTOR\",\"unidadeIds\":[" + sede.getId() + "]}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("EMAIL_DUPLICADO")));
        enviar(post("/api/v1/usuarios"), admin, "{\"nome\":\"Senha curta\",\"email\":\"curta@teste.local\""
                + ",\"senha\":\"123\",\"perfil\":\"GESTOR\",\"unidadeIds\":[" + sede.getId() + "]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo", is("senha")));
    }

    @Test
    void gestorNaoAcessaCadastroDeUsuarios() throws Exception {
        String gestor = token(GESTOR_SEDE, SENHA);
        mvc.perform(get("/api/v1/usuarios").header("Authorization", "Bearer " + gestor))
                .andExpect(status().isForbidden());
    }

    @Test
    void editarSemSenhaMantemSenhaEInativarBloqueiaLogin() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        String email = "editar." + UUID.randomUUID().toString().substring(0, 6) + "@teste.local";
        String json = enviar(post("/api/v1/usuarios"), admin, "{\"nome\":\"Para editar\",\"email\":\"" + email
                + "\",\"senha\":\"SenhaForte1\",\"perfil\":\"GESTOR\",\"unidadeIds\":[" + ceilandia.getId() + "]}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(json, "$.id");

        enviar(put("/api/v1/usuarios/" + id), admin, "{\"nome\":\"Editado\",\"email\":\"" + email
                + "\",\"perfil\":\"GESTOR\",\"unidadeIds\":[" + ceilandia.getId() + "," + sede.getId() + "]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome", is("Editado")))
                .andExpect(jsonPath("$.unidades.length()", is(2)));
        token(email, "SenhaForte1"); // senha antiga continua valendo

        enviar(patch("/api/v1/usuarios/" + id + "/status"), admin, "{\"ativo\":false}")
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"SenhaForte1\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/usuarios").param("ativo", "true").param("size", "200")
                .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].email", not(hasItem(email))));
    }

    @Test
    void adminNaoInativaASiMesmo() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        Long id = usuarioRepository.findByEmailIgnoreCase(ADMIN_EMAIL).orElseThrow().getId();
        enviar(patch("/api/v1/usuarios/" + id + "/status"), admin, "{\"ativo\":false}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("INATIVAR_PROPRIO_USUARIO")));
    }
}
