package com.nexordem.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Empresa;
import com.nexordem.entidade.Sistema;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.SituacaoEmpresa;
import com.nexordem.repository.EmpresaRepository;
import com.nexordem.repository.EmpresaSistemaRepository;
import com.nexordem.repository.SistemaRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

/**
 * Fase 1 do hub: empresas e sistemas no banco, administrador master criado pela configuracao e bloqueado nas APIs
 * dos sistemas, e tudo o que existia continua igual para a OAB/DF.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "hub.master.email=Master@Teste.local", "hub.master.senha=SenhaMaster#1",
        "hub.master.nome=Dono da plataforma" })
class HubFase1IntegrationTest {

    private static final String ADMIN_EMAIL = "admin@teste.local";
    private static final String ADMIN_SENHA = "SenhaAdminTeste#1";
    private static final String MASTER_EMAIL = "master@teste.local";
    private static final String MASTER_SENHA = "SenhaMaster#1";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private EmpresaRepository empresas;
    @Autowired
    private SistemaRepository sistemas;
    @Autowired
    private EmpresaSistemaRepository liberacoes;
    @Autowired
    private UnidadeRepository unidades;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private CriadorAdminMaster criadorMaster;
    @Autowired
    private JdbcTemplate jdbc;

    private Long empresaDa(String tabela, Number id) {
        return jdbc.queryForObject("select empresa_id from " + tabela + " where id = ?", Long.class, id.longValue());
    }

    private String token(String email, String senha) throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }

    // ---------------- dados semeados ----------------

    @Test
    @Transactional(readOnly = true)
    void oabdfEaEmpresaUmComOSistemaAtualLiberado() {
        Empresa oab = empresas.findById(Empresa.ID_OABDF).orElseThrow();
        assertThat(oab.getSlug()).isEqualTo("oabdf");
        assertThat(oab.getNomeExibicao()).isEqualTo("OAB/DF");
        assertThat(oab.getSituacao()).isEqualTo(SituacaoEmpresa.ATIVA);

        Sistema sistema = sistemas.findByCodigo(Sistema.GESTAO_COMISSOES_EVENTOS).orElseThrow();
        assertThat(sistema.isAtivo()).isTrue();
        assertThat(sistema.isNaLanding()).isTrue();
        assertThat(sistema.getRotaEntrada()).isEqualTo("/inicio");

        var liberacao = liberacoes.findByEmpresaIdAndSistemaCodigo(oab.getId(), Sistema.GESTAO_COMISSOES_EVENTOS)
                .orElseThrow();
        assertThat(liberacao.isVigente(LocalDate.now())).isTrue();
        assertThat(liberacoes.findByEmpresaComSistema(oab.getId())).hasSize(1);
    }

    @Test
    @Transactional(readOnly = true)
    void unidadesEUsuariosAtuaisSaoDaOabdf() {
        assertThat(unidades.findAll()).isNotEmpty()
                .allSatisfy(u -> assertThat(u.getEmpresa().getId()).isEqualTo(Empresa.ID_OABDF));
        assertThat(usuarios.findAll()).isNotEmpty().allSatisfy(u -> {
            if (u.getPerfil() == Perfil.ADMIN_MASTER) {
                assertThat(u.getEmpresa()).isNull();
            } else {
                assertThat(u.getEmpresa().getId()).isEqualTo(Empresa.ID_OABDF);
            }
        });
    }

    // ---------------- administrador master ----------------

    @Test
    @Transactional(readOnly = true)
    void masterECriadoPelaConfiguracaoSemEmpresaESemUnidade() {
        var master = usuarios.findByEmailIgnoreCase(MASTER_EMAIL).orElseThrow();
        assertThat(master.getPerfil()).isEqualTo(Perfil.ADMIN_MASTER);
        assertThat(master.getEmpresa()).isNull();
        assertThat(master.getUnidades()).isEmpty();
        assertThat(master.getNome()).isEqualTo("Dono da plataforma");
        assertThat(master.getSenhaHash()).doesNotContain(MASTER_SENHA);
        // rodar de novo nao cria outro nem altera o existente
        assertThat(criadorMaster.criarSeConfigurado()).isFalse();
    }

    @Test
    void masterEntraEVeOProprioUsuario() throws Exception {
        String master = token(MASTER_EMAIL, MASTER_SENHA);
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + master))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil", is("ADMIN_MASTER")))
                .andExpect(jsonPath("$.unidades.length()", is(0)));
        mvc.perform(get("/api/v1/usuarios/me/preferencias").header("Authorization", "Bearer " + master))
                .andExpect(status().isOk());
    }

    @Test
    void masterNaoAcessaAsApisDosSistemas() throws Exception {
        String master = token(MASTER_EMAIL, MASTER_SENHA);
        for (String url : new String[] { "/api/v1/unidades", "/api/v1/eventos", "/api/v1/pessoas", "/api/v1/comissoes",
                "/api/v1/tipos-pessoa", "/api/v1/categorias-participante", "/api/v1/usuarios", "/api/v1/auditoria",
                "/api/v1/logotipos", "/api/v1/mailing/campanhas", "/api/v1/modelos-certificado" }) {
            mvc.perform(get(url).header("Authorization", "Bearer " + master))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo", is("ACESSO_NEGADO")));
        }
        mvc.perform(post("/api/v1/unidades").header("Authorization", "Bearer " + master)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Nao pode\",\"tipo\":\"SEDE\",\"uf\":\"DF\"}"))
                .andExpect(status().isForbidden());
    }

    // ---------------- administrador da empresa (SUPER_ADMIN de hoje) ----------------

    @Test
    void administradorNaoCriaNemVeOMaster() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        Long masterId = usuarios.findByEmailIgnoreCase(MASTER_EMAIL).orElseThrow().getId();

        mvc.perform(post("/api/v1/usuarios").header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Outro master\",\"email\":\"outro.master@teste.local\",\"senha\":\"SenhaForte1\","
                        + "\"perfil\":\"ADMIN_MASTER\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("PERFIL_INVALIDO")));

        mvc.perform(get("/api/v1/usuarios").param("size", "500").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].perfil", everyItem(not(is("ADMIN_MASTER")))));
        mvc.perform(get("/api/v1/usuarios/" + masterId).header("Authorization", "Bearer " + admin))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/usuarios/" + masterId + "/status").header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"ativo\":false}"))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/usuarios/" + masterId).header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"x\",\"email\":\"" + MASTER_EMAIL + "\",\"perfil\":\"SUPER_ADMIN\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void unidadeEUsuarioNovosFicamNaEmpresaDoAdministrador() throws Exception {
        String admin = token(ADMIN_EMAIL, ADMIN_SENHA);
        String sufixo = UUID.randomUUID().toString().substring(0, 8);

        String unidade = mvc.perform(post("/api/v1/unidades").header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Sede nova " + sufixo + "\",\"tipo\":\"SEDE\",\"cidade\":\"Brasília\",\"uf\":\"DF\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer unidadeId = JsonPath.read(unidade, "$.id");
        assertThat(empresaDa("unidade", unidadeId)).isEqualTo(Empresa.ID_OABDF);

        String subsecao = mvc.perform(post("/api/v1/unidades").header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Sub " + sufixo + "\",\"tipo\":\"SUBSECAO\",\"uf\":\"DF\",\"unidadePaiId\":"
                        + unidadeId + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer subId = JsonPath.read(subsecao, "$.id");
        assertThat(empresaDa("unidade", subId)).isEqualTo(Empresa.ID_OABDF);

        String email = "novo." + sufixo + "@teste.local";
        mvc.perform(post("/api/v1/usuarios").header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Novo\",\"email\":\"" + email + "\",\"senha\":\"SenhaForte1\","
                        + "\"perfil\":\"GESTOR\",\"unidadeIds\":[" + unidadeId + "]}"))
                .andExpect(status().isCreated());
        assertThat(empresaDa("usuario", usuarios.findByEmailIgnoreCase(email).orElseThrow().getId()))
                .isEqualTo(Empresa.ID_OABDF);
    }
}
