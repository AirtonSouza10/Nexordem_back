package com.nexordem.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import javax.imageio.ImageIO;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.EmpresasTeste;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Empresa;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.EmpresaRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

/**
 * Isolamento entre empresas (Fase 2B): tipos de pessoa, categorias, modelos, regras de desconto, logotipos e
 * auditoria sao de cada empresa; as telas publicas usam a empresa padrao (OAB/DF) ou a informada por slug.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IsolamentoCadastrosIntegrationTest {

    private static final String ADMIN_A = "admin@teste.local";
    private static final String SENHA_ADMIN_A = "SenhaAdminTeste#1";
    private static final String ADMIN_B = "admin.b@empresa-b.local";
    private static final String SENHA_B = "SenhaEmpresaB#1";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private EmpresaRepository empresas;
    @Autowired
    private UnidadeRepository unidades;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private PasswordEncoder encoder;
    @Autowired
    private CadastrosPadraoEmpresa cadastrosPadrao;
    @Autowired
    private com.nexordem.repository.EmpresaSistemaRepository liberacoes;
    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    private Unidade sedeB;

    @BeforeEach
    void preparar() {
        Empresa b = empresas.findBySlug("empresa-b").orElseGet(() -> {
            Empresa e = new Empresa();
            e.setNome("Empresa B Ltda");
            e.setNomeExibicao("Empresa B");
            e.setSlug("empresa-b");
            return empresas.save(e);
        });
        cadastrosPadrao.criar(b.getId());
        EmpresasTeste.liberarSistemaAtual(liberacoes, b);
        sedeB = unidades.findAll().stream().filter(u -> u.getEmpresa().getId().equals(b.getId())).findFirst()
                .orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setEmpresa(b);
                    u.setNome("OAB/DF - Sede");
                    u.setTipo(TipoUnidade.SEDE);
                    u.setUf("SP");
                    return unidades.save(u);
                });
        if (!usuarios.existsByEmailIgnoreCase(ADMIN_B)) {
            Usuario u = new Usuario();
            u.setEmpresa(b);
            u.setNome(ADMIN_B);
            u.setEmail(ADMIN_B);
            u.setSenhaHash(encoder.encode(SENHA_B));
            u.setPerfil(Perfil.SUPER_ADMIN);
            u.setUnidades(Set.of());
            usuarios.save(u);
        }
    }

    @Test
    void tiposDePessoaECategoriasSaoDeCadaEmpresa() throws Exception {
        String a = token(ADMIN_A, SENHA_ADMIN_A);
        String b = token(ADMIN_B, SENHA_B);

        List<Integer> tiposA = ids(ler("/api/v1/tipos-pessoa", a).andExpect(status().isOk()));
        List<Integer> tiposB = ids(ler("/api/v1/tipos-pessoa", b).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigo", hasItem("ADVOGADO")))
                .andExpect(jsonPath("$[*].codigo", hasItem("ESTUDANTE")))
                .andExpect(jsonPath("$[*].codigo", hasItem("MEMBRO_OUVINTE"))));
        assertThat(tiposB).doesNotContainAnyElementsOf(tiposA);

        // o mesmo nome pode existir nas duas empresas
        String nome = "Consultor " + UUID.randomUUID().toString().substring(0, 6);
        String tipo = "{\"nome\":\"" + nome + "\",\"cargoPadrao\":\"OUVINTE\",\"permiteDiretoria\":false,\"publico\":true}";
        enviar(post("/api/v1/tipos-pessoa"), a, tipo).andExpect(status().isCreated());
        long tipoB = id(enviar(post("/api/v1/tipos-pessoa"), b, tipo).andExpect(status().isCreated()));

        // nao altera o tipo da outra empresa
        enviar(put("/api/v1/tipos-pessoa/" + tiposA.getFirst()), b, tipo).andExpect(status().isNotFound());
        enviar(patch("/api/v1/tipos-pessoa/" + tipoB + "/status"), a, "{\"ativo\":false}")
                .andExpect(status().isNotFound());

        List<Integer> categoriasA = ids(ler("/api/v1/categorias-participante", a).andExpect(status().isOk()));
        List<Integer> categoriasB = ids(ler("/api/v1/categorias-participante", b).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigo", hasItem("PUBLICO_GERAL"))));
        assertThat(categoriasB).doesNotContainAnyElementsOf(categoriasA);
        enviar(patch("/api/v1/categorias-participante/" + categoriasA.getFirst() + "/status"), b, "{\"ativo\":false}")
                .andExpect(status().isNotFound());
    }

    @Test
    void telasPublicasUsamAEmpresaPadraoOuAInformada() throws Exception {
        // sem empresa: a padrao (OAB/DF), como antes do hub
        mvc.perform(get("/api/v1/publico/unidades")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem(sedeB.getId().intValue()))));
        List<Integer> deB = unidades.findAll().stream()
                .filter(u -> u.isAtivo() && u.getEmpresa().getId().equals(sedeB.getEmpresa().getId()))
                .map(u -> u.getId().intValue()).toList();
        assertThat(ids(mvc.perform(get("/api/v1/publico/unidades").param("empresa", "empresa-b"))
                .andExpect(status().isOk()))).contains(sedeB.getId().intValue()).containsExactlyInAnyOrderElementsOf(deB);
        mvc.perform(get("/api/v1/publico/tipos-pessoa").param("empresa", "empresa-b")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigo", hasItem("ADVOGADO")));
        mvc.perform(get("/api/v1/publico/eventos").param("empresa", "empresa-b")).andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
        mvc.perform(get("/api/v1/publico/eventos").param("empresa", "nao-existe")).andExpect(status().isNotFound());

        // logotipo geral de B so aparece para B
        String b = token(ADMIN_B, SENHA_B);
        long logoB = id(mvc.perform(multipart("/api/v1/logotipos")
                .file(new MockMultipartFile("arquivo", "b.png", "image/png", png()))
                .param("variante", "MONOCROMATICO").param("nome", "Logo da empresa B")
                .header("Authorization", "Bearer " + b)).andExpect(status().isCreated()));
        mvc.perform(get("/api/v1/publico/logotipos").param("empresa", "empresa-b")).andExpect(status().isOk())
                .andExpect(jsonPath("$.monocromatico.nome", is("Logo da empresa B")));
        mvc.perform(get("/api/v1/publico/logotipos")).andExpect(status().isOk())
                .andExpect(jsonPath("$.monocromatico.nome", not(is("Logo da empresa B"))));
        mvc.perform(get("/api/v1/publico/logotipos").param("unidadeId", sedeB.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.monocromatico.nome", is("Logo da empresa B")));

        String a = token(ADMIN_A, SENHA_ADMIN_A);
        mvc.perform(patch("/api/v1/logotipos/" + logoB + "/padrao").header("Authorization", "Bearer " + a))
                .andExpect(status().isNotFound());
        ler("/api/v1/logotipos", a).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem((int) logoB))));
    }

    @Test
    void modelosDescontosEAuditoriaDeOutraEmpresaNaoAparecem() throws Exception {
        String a = token(ADMIN_A, SENHA_ADMIN_A);
        String b = token(ADMIN_B, SENHA_B);

        long modeloA = id(enviar(post("/api/v1/modelos-email"), a, """
                {"unidadeId":null,"nome":"Modelo geral A","finalidade":"LEMBRETE","assunto":"Lembrete",
                 "corpoHtml":"<p>Olá</p>","ativo":false}""").andExpect(status().isCreated()));
        ler("/api/v1/modelos-email/" + modeloA, b).andExpect(status().isNotFound());
        ler("/api/v1/modelos-email", b).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem((int) modeloA))));

        long regraA = id(enviar(post("/api/v1/regras-desconto"), a, """
                {"nome":"Desconto geral A","tipo":"PERCENTUAL","valor":10,"criterio":"CUPOM",
                 "codigoCupom":"CUPOMA","ativo":true,"unidadeId":null}""").andExpect(status().isCreated()));
        ler("/api/v1/regras-desconto", b).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem((int) regraA))));
        enviar(put("/api/v1/regras-desconto/" + regraA), b, """
                {"nome":"Tomada","tipo":"PERCENTUAL","valor":10,"criterio":"CUPOM","codigoCupom":"CUPOMA",
                 "ativo":true,"unidadeId":null}""").andExpect(status().isNotFound());

        // auditoria: cada empresa ve so a sua
        long categoriaB = id(enviar(post("/api/v1/categorias-participante"), b,
                "{\"nome\":\"Professor " + UUID.randomUUID().toString().substring(0, 6) + "\"}")
                .andExpect(status().isCreated()));
        ler("/api/v1/auditoria?entidade=CategoriaParticipante&entidadeId=" + categoriaB, b).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
        ler("/api/v1/auditoria?entidade=CategoriaParticipante&entidadeId=" + categoriaB, a).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", empty()));
        ler("/api/v1/auditoria?entidade=ModeloEmail&entidadeId=" + modeloA, b).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", empty()));
        ler("/api/v1/auditoria/entidades", b).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasItem("CategoriaParticipante")))
                .andExpect(jsonPath("$", not(hasItem("ModeloEmail"))));
    }

    @Test
    void inscricaoPublicaUsaOsCadastrosEAAuditoriaDaEmpresaDaUnidade() throws Exception {
        String b = token(ADMIN_B, SENHA_B);
        long comissao = id(enviar(post("/api/v1/unidades/" + sedeB.getId() + "/comissoes"), b,
                "{\"nome\":\"Comissão pública " + UUID.randomUUID().toString().substring(0, 6) + "\"}")
                .andExpect(status().isCreated()));
        String cpf = com.nexordem.utils.CpfUtilsTest.gerar(880_000 + System.nanoTime() % 100_000);
        mvc.perform(post("/api/v1/publico/inscricoes").contentType(MediaType.APPLICATION_JSON).content(
                "{\"nomeCompleto\":\"Inscrito B\",\"cpf\":\"" + cpf + "\",\"tipo\":\"ESTUDANTE\","
                        + "\"email\":\"form.b@teste.local\",\"telefone\":\"(61) 98888-7777\",\"unidadeId\":"
                        + sedeB.getId() + ",\"comissaoIds\":[" + comissao + "],\"consentimento\":true,\"site\":\"\"}"))
                .andExpect(status().isCreated());

        Long empresaB = sedeB.getEmpresa().getId();
        Long pessoa = jdbc.queryForObject("select id from pessoa where cpf = ?", Long.class, cpf);
        assertThat(jdbc.queryForObject("select empresa_id from pessoa where id = ?", Long.class, pessoa))
                .isEqualTo(empresaB);
        // sem usuario logado, a auditoria fica com a empresa da unidade escolhida
        assertThat(jdbc.queryForList("select empresa_id from auditoria where entidade = 'Pessoa' and entidade_id = ?",
                Long.class, pessoa)).isNotEmpty().containsOnly(empresaB);
    }

    // ------------------------------------------------------------------ apoio

    private String token(String email, String senha) throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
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

    private static List<Integer> ids(ResultActions r) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$[*].id");
    }

    private static byte[] png() throws Exception {
        BufferedImage img = new BufferedImage(800, 200, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
