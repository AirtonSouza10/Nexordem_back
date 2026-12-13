package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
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
class TipoPessoaDashboardIntegrationTest {

    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime() % 100_000_000L + 600_000_000L);
    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR = "gestor.f5@teste.local";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Unidade unidade;
    private String admin;
    private String gestor;

    @BeforeEach
    void preparar() throws Exception {
        Unidade sede = unidadeRepository.findAll().stream().filter(u -> u.getTipo() == TipoUnidade.SEDE).findFirst()
                .orElseThrow();
        unidade = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Sobradinho F5")).findFirst()
                .orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setNome("Sobradinho F5");
                    u.setTipo(TipoUnidade.SUBSECAO);
                    u.setUnidadePai(sede);
                    return unidadeRepository.save(u);
                });
        if (!usuarioRepository.existsByEmailIgnoreCase(GESTOR)) {
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome("Gestor F5");
            u.setEmail(GESTOR);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(unidade));
            usuarioRepository.save(u);
        }
        admin = token("admin@teste.local", "SenhaAdminTeste#1");
        gestor = token(GESTOR, SENHA);
    }

    @Test
    void novoTipoDePessoaSegueARegraDeCargoDoCadastro() throws Exception {
        String nome = "Servidor " + UUID.randomUUID().toString().substring(0, 6);
        String json = enviar(post("/api/v1/tipos-pessoa"), admin,
                "{\"nome\":\"" + nome + "\",\"cargoPadrao\":\"OUVINTE\",\"permiteDiretoria\":false,\"publico\":true}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.exigeOab", is(false)))
                .andReturn().getResponse().getContentAsString();
        Long tipoId = ((Number) JsonPath.read(json, "$.id")).longValue();
        String codigo = JsonPath.read(json, "$.codigo");
        assertThat(codigo).startsWith("SERVIDOR_");

        // aparece no formulario publico
        String publicos = mvc.perform(get("/api/v1/publico/tipos-pessoa")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> codigos = JsonPath.read(publicos, "$[*].codigo");
        assertThat(codigos).contains(codigo, "ADVOGADO");

        // pessoa do novo tipo: so pode ser ouvinte
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());
        Long pessoa = id(enviar(post("/api/v1/pessoas"), gestor, "{\"nomeCompleto\":\"Servidor Teste\",\"cpf\":\"" + cpf
                + "\",\"tipo\":\"" + codigo + "\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoNome", is(nome))));
        Long comissao = id(enviar(post("/api/v1/unidades/" + unidade.getId() + "/comissoes"), gestor,
                "{\"nome\":\"Comissão " + UUID.randomUUID().toString().substring(0, 8) + "\"}"));
        enviar(post("/api/v1/comissoes/" + comissao + "/vinculos"), gestor, "{\"pessoaId\":" + pessoa + ",\"cargo\":\"MEMBRO\"}")
                .andExpect(jsonPath("$.codigo", is("CARGO_INCOMPATIVEL")));
        enviar(post("/api/v1/comissoes/" + comissao + "/vinculos"), gestor, "{\"pessoaId\":" + pessoa + ",\"cargo\":\"OUVINTE\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pessoaTipoNome", is(nome)));

        // com pessoas cadastradas, a regra nao muda; o nome sim
        enviar(put("/api/v1/tipos-pessoa/" + tipoId), admin,
                "{\"nome\":\"" + nome + "\",\"cargoPadrao\":\"MEMBRO\",\"permiteDiretoria\":false,\"publico\":true}")
                .andExpect(jsonPath("$.codigo", is("TIPO_EM_USO")));
        enviar(put("/api/v1/tipos-pessoa/" + tipoId), admin,
                "{\"nome\":\"" + nome + " (DF)\",\"cargoPadrao\":\"OUVINTE\",\"permiteDiretoria\":false,\"publico\":false}")
                .andExpect(status().isOk());

        // inativo: nao serve para novos cadastros
        enviar(patch("/api/v1/tipos-pessoa/" + tipoId + "/status"), admin, "{\"ativo\":false}").andExpect(status().isOk());
        enviar(post("/api/v1/pessoas"), gestor, "{\"nomeCompleto\":\"Outro\",\"cpf\":\""
                + CpfUtilsTest.gerar(SEQ.incrementAndGet()) + "\",\"tipo\":\"" + codigo + "\"}")
                .andExpect(jsonPath("$.codigo", is("TIPO_INVALIDO")));
    }

    @Test
    void regrasDoCadastroDeTipos() throws Exception {
        enviar(post("/api/v1/tipos-pessoa"), admin,
                "{\"nome\":\"Estudante\",\"cargoPadrao\":\"ESTUDANTE\",\"permiteDiretoria\":false,\"publico\":true}")
                .andExpect(jsonPath("$.codigo", is("TIPO_DUPLICADO")));
        enviar(post("/api/v1/tipos-pessoa"), admin,
                "{\"nome\":\"Tipo X\",\"cargoPadrao\":\"OUVINTE\",\"permiteDiretoria\":true,\"publico\":true}")
                .andExpect(jsonPath("$.codigo", is("DIRETORIA_EXIGE_MEMBRO")));
        enviar(post("/api/v1/tipos-pessoa"), admin,
                "{\"nome\":\"Tipo Y\",\"cargoPadrao\":\"PRESIDENTE\",\"permiteDiretoria\":false,\"publico\":true}")
                .andExpect(jsonPath("$.codigo", is("CARGO_PADRAO_INVALIDO")));
        enviar(post("/api/v1/tipos-pessoa"), gestor,
                "{\"nome\":\"Tipo Z\",\"cargoPadrao\":\"OUVINTE\",\"permiteDiretoria\":false,\"publico\":true}")
                .andExpect(status().isForbidden());

        String lista = obter("/api/v1/tipos-pessoa", gestor).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        Integer advogado = JsonPath.<List<Integer>>read(lista, "$[?(@.codigo == 'ADVOGADO')].id").get(0);
        enviar(patch("/api/v1/tipos-pessoa/" + advogado + "/status"), admin, "{\"ativo\":false}")
                .andExpect(jsonPath("$.codigo", is("TIPO_DO_SISTEMA")));
    }

    @Test
    void dashboardDaUnidadeSomaAsComissoesERespeitaOEscopo() throws Exception {
        Long comissao = id(enviar(post("/api/v1/unidades/" + unidade.getId() + "/comissoes"), gestor,
                "{\"nome\":\"Comissão Dash " + UUID.randomUUID().toString().substring(0, 8) + "\"}"));
        String[] cargos = { "PRESIDENTE", "VICE_PRESIDENTE", "SECRETARIO_GERAL", "SECRETARIO_ADJUNTO", "MEMBRO" };
        for (String cargo : cargos) {
            String oab = String.valueOf(SEQ.incrementAndGet());
            Long p = id(enviar(post("/api/v1/pessoas"), gestor, "{\"nomeCompleto\":\"Adv " + oab + "\",\"oabNumero\":\""
                    + oab + "\",\"tipo\":\"ADVOGADO\"}"));
            enviar(post("/api/v1/comissoes/" + comissao + "/vinculos"), gestor,
                    "{\"pessoaId\":" + p + ",\"cargo\":\"" + cargo + "\"}").andExpect(status().isCreated());
        }

        String json = obter("/api/v1/dashboard/unidades/" + unidade.getId(), gestor).andExpect(status().isOk())
                .andExpect(jsonPath("$.unidadeNome", is("Sobradinho F5")))
                .andReturn().getResponse().getContentAsString();
        List<Integer> preenchidos = JsonPath.read(json,
                "$.comissoes[?(@.id == " + comissao + ")].contagem.cargosDiretoriaPreenchidos");
        assertThat(preenchidos).containsExactly(4);
        List<String> status = JsonPath.read(json, "$.comissoes[?(@.id == " + comissao + ")].statusDiretoria");
        assertThat(status).containsExactly("OK");
        Integer advogados = JsonPath.read(json, "$.totais.advogados");
        Integer unicas = JsonPath.read(json, "$.totais.pessoasUnicas");
        assertThat(advogados).isGreaterThanOrEqualTo(5);
        assertThat(unicas).isGreaterThanOrEqualTo(5);

        Long ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow().getId();
        obter("/api/v1/dashboard/unidades/" + ceilandia, gestor).andExpect(status().isForbidden());
        obter("/api/v1/dashboard/unidades/" + ceilandia, admin).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------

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

    private ResultActions obter(String url, String token) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + token));
    }

    private static Long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
}
