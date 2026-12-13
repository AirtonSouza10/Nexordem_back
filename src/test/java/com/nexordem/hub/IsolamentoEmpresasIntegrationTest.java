package com.nexordem.hub;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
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
import com.nexordem.utils.CpfUtilsTest;

/**
 * Isolamento entre empresas (Fase 2A): um usuario da empresa B nao ve nem altera dados da OAB/DF (empresa A), e
 * vice-versa, nos recursos principais: unidades, usuarios, comissoes, pessoas, eventos, inscricoes, certificados,
 * dashboard, exportacoes e mailing.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IsolamentoEmpresasIntegrationTest {

    private static final String ADMIN_A = "admin@teste.local";
    private static final String SENHA_ADMIN_A = "SenhaAdminTeste#1";
    private static final String ADMIN_B = "admin.b@empresa-b.local";
    private static final String GESTOR_B = "gestor.b@empresa-b.local";
    private static final String SENHA_B = "SenhaEmpresaB#1";
    private static final AtomicLong SEQ = new AtomicLong(700_000);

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

    private Unidade sedeA;
    private Unidade sedeB;
    private Long adminAId;

    @BeforeEach
    void preparar() {
        sedeA = unidades.findAll().stream().filter(u -> u.getNome().equals("OAB/DF - Sede")).findFirst().orElseThrow();
        adminAId = usuarios.findByEmailIgnoreCase(ADMIN_A).orElseThrow().getId();
        Empresa b = empresas.findBySlug("empresa-b").orElseGet(() -> {
            Empresa e = new Empresa();
            e.setNome("Empresa B Ltda");
            e.setNomeExibicao("Empresa B");
            e.setSlug("empresa-b");
            return empresas.save(e);
        });
        sedeB = unidades.findAll().stream().filter(u -> u.getEmpresa().getId().equals(b.getId())).findFirst()
                .orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setEmpresa(b);
                    u.setNome("OAB/DF - Sede"); // mesmo nome da sede da OAB/DF: permitido em outra empresa
                    u.setTipo(TipoUnidade.SEDE);
                    u.setUf("SP");
                    return unidades.save(u);
                });
        cadastrosPadrao.criar(b.getId());
        EmpresasTeste.liberarSistemaAtual(liberacoes, b);
        criarUsuario(ADMIN_B, b, Perfil.SUPER_ADMIN, Set.of());
        criarUsuario(GESTOR_B, b, Perfil.GESTOR, Set.of(sedeB));
    }

    private void criarUsuario(String email, Empresa empresa, Perfil perfil, Set<Unidade> unidadesDoUsuario) {
        if (usuarios.existsByEmailIgnoreCase(email)) {
            return;
        }
        Usuario u = new Usuario();
        u.setEmpresa(empresa);
        u.setNome(email);
        u.setEmail(email);
        u.setSenhaHash(encoder.encode(SENHA_B));
        u.setPerfil(perfil);
        u.setUnidades(unidadesDoUsuario);
        usuarios.save(u);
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

    private static String evento(String titulo, Long unidadeId) {
        LocalDateTime inicio = LocalDateTime.now().plusDays(30).withNano(0);
        return """
                {"unidadeId":%d,"comissaoId":null,"titulo":"%s","slug":null,"descricao":null,"tipo":"CURSO",
                 "modalidade":"PRESENCIAL","local":"Auditório","endereco":null,"linkTransmissao":null,
                 "dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,"cargaHorariaTotal":null,
                 "capacidade":100,"permiteListaEspera":true,"inscricoesAbertura":null,"inscricoesEncerramento":null,
                 "gratuito":true,"valorBase":null,"instrucoesPagamento":null,"horasLimiteCancelamento":24,
                 "frequenciaMinimaCertificado":75,"publico":false}"""
                .formatted(unidadeId, titulo, inicio, inicio.plusDays(2));
    }

    private long pessoa(String token, String cpf) throws Exception {
        return id(enviar(post("/api/v1/pessoas"), token, "{\"nomeCompleto\":\"Pessoa " + cpf + "\",\"cpf\":\"" + cpf
                + "\",\"tipo\":\"ESTUDANTE\"}").andExpect(status().isCreated()));
    }

    private long comissao(String token, Long unidadeId) throws Exception {
        return id(enviar(post("/api/v1/unidades/" + unidadeId + "/comissoes"), token,
                "{\"nome\":\"Comissão " + UUID.randomUUID().toString().substring(0, 8) + "\"}")
                .andExpect(status().isCreated()));
    }

    // ------------------------------------------------------------------ unidades

    @Test
    void unidadesDeUmaEmpresaNaoAparecemParaAOutra() throws Exception {
        String b = token(ADMIN_B, SENHA_B);
        String a = token(ADMIN_A, SENHA_ADMIN_A);

        ler("/api/v1/unidades?size=500", b).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", not(hasItem(sedeA.getId().intValue()))))
                .andExpect(jsonPath("$.content[*].id", hasItem(sedeB.getId().intValue())));
        ler("/api/v1/unidades?size=500", a).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", not(hasItem(sedeB.getId().intValue()))))
                .andExpect(jsonPath("$.content[*].id", hasItem(sedeA.getId().intValue())));

        ler("/api/v1/unidades/" + sedeA.getId(), b).andExpect(status().isForbidden());
        ler("/api/v1/unidades/" + sedeB.getId(), a).andExpect(status().isForbidden());
    }

    @Test
    void administradorNaoAlteraUnidadeDeOutraEmpresa() throws Exception {
        String b = token(ADMIN_B, SENHA_B);
        enviar(put("/api/v1/unidades/" + sedeA.getId()), b,
                "{\"nome\":\"Invadida\",\"tipo\":\"SEDE\",\"uf\":\"DF\"}").andExpect(status().isForbidden());
        enviar(patch("/api/v1/unidades/" + sedeA.getId() + "/status"), b, "{\"ativo\":false}")
                .andExpect(status().isForbidden());
        // subsecao pendurada na sede da outra empresa
        enviar(post("/api/v1/unidades"), b, "{\"nome\":\"Sub intrusa\",\"tipo\":\"SUBSECAO\",\"uf\":\"DF\","
                + "\"unidadePaiId\":" + sedeA.getId() + "}").andExpect(status().isForbidden());
        // mesmo nome e tipo de uma unidade de outra empresa e permitido
        String nome = "Unidade comum " + UUID.randomUUID().toString().substring(0, 6);
        enviar(post("/api/v1/unidades"), b, "{\"nome\":\"" + nome + "\",\"tipo\":\"SEDE\",\"uf\":\"SP\"}")
                .andExpect(status().isCreated());
        enviar(post("/api/v1/unidades"), token(ADMIN_A, SENHA_ADMIN_A),
                "{\"nome\":\"" + nome + "\",\"tipo\":\"SEDE\",\"uf\":\"DF\"}").andExpect(status().isCreated());
    }

    // ------------------------------------------------------------------ usuarios

    @Test
    void usuariosDeOutraEmpresaNaoAparecemNemSaoAlterados() throws Exception {
        String b = token(ADMIN_B, SENHA_B);
        ler("/api/v1/usuarios?size=500", b).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].email", hasItem(GESTOR_B)))
                .andExpect(jsonPath("$.content[*].email", not(hasItem(ADMIN_A))));
        ler("/api/v1/usuarios/" + adminAId, b).andExpect(status().isNotFound());
        enviar(patch("/api/v1/usuarios/" + adminAId + "/status"), b, "{\"ativo\":false}")
                .andExpect(status().isNotFound());
        // nao vincula usuario novo a unidade de outra empresa
        enviar(post("/api/v1/usuarios"), b, "{\"nome\":\"X\",\"email\":\"x." + SEQ.incrementAndGet()
                + "@empresa-b.local\",\"senha\":\"SenhaForte1\",\"perfil\":\"GESTOR\",\"unidadeIds\":[" + sedeA.getId()
                + "]}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("UNIDADE_INEXISTENTE")));

        ler("/api/v1/usuarios?size=500", token(ADMIN_A, SENHA_ADMIN_A))
                .andExpect(jsonPath("$.content[*].email", not(hasItem(ADMIN_B))))
                .andExpect(jsonPath("$.content[*].email", not(hasItem(GESTOR_B))));
    }

    // ------------------------------------------------------------------ comissoes, dashboard, exportacao

    @Test
    void comissoesDashboardEExportacaoDeOutraEmpresaSaoNegados() throws Exception {
        String a = token(ADMIN_A, SENHA_ADMIN_A);
        String b = token(ADMIN_B, SENHA_B);
        long comissaoA = comissao(a, sedeA.getId());

        ler("/api/v1/unidades/" + sedeA.getId() + "/comissoes", b).andExpect(status().isForbidden());
        ler("/api/v1/comissoes/" + comissaoA, b).andExpect(status().isForbidden());
        enviar(put("/api/v1/comissoes/" + comissaoA), b, "{\"nome\":\"Invadida\"}").andExpect(status().isForbidden());
        enviar(post("/api/v1/unidades/" + sedeA.getId() + "/comissoes"), b, "{\"nome\":\"Intrusa\"}")
                .andExpect(status().isForbidden());
        ler("/api/v1/dashboard/unidades/" + sedeA.getId(), b).andExpect(status().isForbidden());
        ler("/api/v1/exportacao/unidades/" + sedeA.getId() + "/comissoes", b).andExpect(status().isForbidden());
        ler("/api/v1/inscricoes?unidadeId=" + sedeA.getId(), b).andExpect(status().isForbidden());

        // o gestor da empresa B, idem
        String gestorB = token(GESTOR_B, SENHA_B);
        ler("/api/v1/comissoes/" + comissaoA, gestorB).andExpect(status().isForbidden());
        ler("/api/v1/dashboard/unidades/" + sedeB.getId(), gestorB).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ pessoas

    @Test
    void pessoasSaoDeCadaEmpresaComCpfUnicoPorEmpresa() throws Exception {
        String a = token(ADMIN_A, SENHA_ADMIN_A);
        String b = token(ADMIN_B, SENHA_B);
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());
        long pessoaA = pessoa(a, cpf);

        // B nao encontra a pessoa de A, nem pela lista, nem por id, nem pelo CPF
        ler("/api/v1/pessoas?size=500&termo=" + cpf, b).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", empty()));
        ler("/api/v1/pessoas/" + pessoaA, b).andExpect(status().isNotFound());
        ler("/api/v1/pessoas/documento?cpf=" + cpf, b).andExpect(status().isNoContent());
        enviar(put("/api/v1/pessoas/" + pessoaA), b,
                "{\"nomeCompleto\":\"Invadida\",\"cpf\":\"" + cpf + "\",\"tipo\":\"ESTUDANTE\"}")
                .andExpect(status().isNotFound());

        // o mesmo CPF pode existir em outra empresa, mas nao duas vezes na mesma
        long pessoaB = pessoa(b, cpf);
        enviar(post("/api/v1/pessoas"), b, "{\"nomeCompleto\":\"Dup\",\"cpf\":\"" + cpf + "\",\"tipo\":\"ESTUDANTE\"}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo", is("CPF_DUPLICADO")));
        ler("/api/v1/pessoas/documento?cpf=" + cpf, a).andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is((int) pessoaA)));
        ler("/api/v1/pessoas/documento?cpf=" + cpf, b).andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is((int) pessoaB)));

        // pessoa sem vinculo nenhum: so a propria empresa enxerga
        ler("/api/v1/pessoas?size=500", a).andExpect(jsonPath("$.content[*].id", not(hasItem((int) pessoaB))));

        // vincular pessoa de outra empresa a uma comissao nao funciona
        long comissaoB = comissao(b, sedeB.getId());
        enviar(post("/api/v1/comissoes/" + comissaoB + "/vinculos"), b,
                "{\"pessoaId\":" + pessoaA + ",\"cargo\":\"MEMBRO\"}").andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ eventos

    @Test
    void eventosInscricoesECertificadosDeOutraEmpresaSaoNegados() throws Exception {
        String a = token(ADMIN_A, SENHA_ADMIN_A);
        String b = token(ADMIN_B, SENHA_B);
        long eventoA = id(enviar(post("/api/v1/eventos"), a, evento("Evento A " + SEQ.incrementAndGet(), sedeA.getId()))
                .andExpect(status().isCreated()));
        long eventoB = id(enviar(post("/api/v1/eventos"), b, evento("Evento B " + SEQ.incrementAndGet(), sedeB.getId()))
                .andExpect(status().isCreated()));

        ler("/api/v1/eventos?size=500", b).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", not(hasItem((int) eventoA))))
                .andExpect(jsonPath("$.content[*].id", hasItem((int) eventoB)));
        ler("/api/v1/eventos?size=500", a)
                .andExpect(jsonPath("$.content[*].id", not(hasItem((int) eventoB))));

        ler("/api/v1/eventos/" + eventoA, b).andExpect(status().isForbidden());
        ler("/api/v1/eventos/" + eventoA + "/inscricoes", b).andExpect(status().isForbidden());
        ler("/api/v1/eventos/" + eventoA + "/certificados/configuracao", b).andExpect(status().isForbidden());
        enviar(put("/api/v1/eventos/" + eventoA), b, evento("Invadido", sedeA.getId()))
                .andExpect(status().isForbidden());
        // nem cria evento numa unidade da outra empresa
        enviar(post("/api/v1/eventos"), b, evento("Intruso", sedeA.getId())).andExpect(status().isForbidden());

        // a equipe do evento so oferece usuarios da propria empresa
        ler("/api/v1/eventos/" + eventoB + "/usuarios-disponiveis", b).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", not(hasItem(ADMIN_A))))
                .andExpect(jsonPath("$[*].email", hasItem(GESTOR_B)));
        ler("/api/v1/eventos/" + eventoA + "/usuarios-disponiveis", a).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", everyItem(not(is(ADMIN_B)))))
                .andExpect(jsonPath("$[*].email", everyItem(not(is(GESTOR_B)))));
    }

    // ------------------------------------------------------------------ mailing

    @Test
    void mailingDeOutraEmpresaENegado() throws Exception {
        String b = token(ADMIN_B, SENHA_B);
        ler("/api/v1/mailing/contatos?unidadeId=" + sedeA.getId(), b).andExpect(status().isForbidden());
        ler("/api/v1/mailing/campanhas?unidadeId=" + sedeA.getId(), b).andExpect(status().isForbidden());
        ler("/api/v1/mailing/contatos?unidadeId=" + sedeB.getId(), b).andExpect(status().isOk());
    }
}
