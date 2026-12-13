package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
class ComissaoPessoaVinculoIntegrationTest {

    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime() % 100_000_000L);
    private static final String ADMIN_EMAIL = "admin@teste.local";
    private static final String ADMIN_SENHA = "SenhaAdminTeste#1";
    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR_CEI = "gestor.cei.f3@teste.local";
    private static final String GESTOR_OUTRA = "gestor.outra.f3@teste.local";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Unidade ceilandia;
    private String admin;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        Unidade sede = unidadeRepository.findAll().stream().filter(u -> u.getTipo() == TipoUnidade.SEDE).findFirst()
                .orElseThrow();
        Unidade outra = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Brazlândia F3"))
                .findFirst().orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setNome("Brazlândia F3");
                    u.setTipo(TipoUnidade.SUBSECAO);
                    u.setUnidadePai(sede);
                    return unidadeRepository.save(u);
                });
        criarGestor(GESTOR_CEI, ceilandia);
        criarGestor(GESTOR_OUTRA, outra);
        admin = token(ADMIN_EMAIL, ADMIN_SENHA);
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

    private ResultActions obter(String url, String token) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + token));
    }

    private static Long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private Long novaComissao(String token) throws Exception {
        return id(enviar(post("/api/v1/unidades/" + ceilandia.getId() + "/comissoes"), token,
                "{\"nome\":\"Comissão " + UUID.randomUUID().toString().substring(0, 8) + "\"}")
                .andExpect(status().isCreated()));
    }

    private Long advogado(String token) throws Exception {
        String oab = String.valueOf(SEQ.incrementAndGet());
        return id(enviar(post("/api/v1/pessoas"), token, "{\"nomeCompleto\":\"Advogado " + oab
                + "\",\"oabNumero\":\"" + oab + "\",\"tipo\":\"ADVOGADO\"}").andExpect(status().isCreated()));
    }

    private Long pessoaComCpf(String token, String tipo) throws Exception {
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());
        return id(enviar(post("/api/v1/pessoas"), token, "{\"nomeCompleto\":\"Pessoa " + cpf + "\",\"cpf\":\"" + cpf
                + "\",\"tipo\":\"" + tipo + "\"}").andExpect(status().isCreated()));
    }

    private ResultActions vincular(String token, Long comissaoId, Long pessoaId, String cargo) throws Exception {
        return enviar(post("/api/v1/comissoes/" + comissaoId + "/vinculos"), token,
                "{\"pessoaId\":" + pessoaId + ",\"cargo\":\"" + cargo + "\"}");
    }

    // ---------------- Comissoes ----------------

    @Test
    void nomeDaComissaoEUnicoNaUnidadeIgnorandoAcentos() throws Exception {
        String nome = "Família " + UUID.randomUUID().toString().substring(0, 6);
        enviar(post("/api/v1/unidades/" + ceilandia.getId() + "/comissoes"), admin, "{\"nome\":\"" + nome + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusDiretoria", is("FALTA_INTEGRANTES")))
                .andExpect(jsonPath("$.contagem.cargosDiretoriaVagos", is(4)));
        enviar(post("/api/v1/unidades/" + ceilandia.getId() + "/comissoes"), admin,
                "{\"nome\":\"  " + nome.toUpperCase().replace("Í", "I") + " \"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("COMISSAO_DUPLICADA")));
    }

    // ---------------- Pessoas ----------------

    @Test
    void regrasDeDocumentoDaPessoa() throws Exception {
        // advogado so com OAB: ok
        advogado(admin);
        // estudante sem CPF: erro
        enviar(post("/api/v1/pessoas"), admin, "{\"nomeCompleto\":\"Sem CPF\",\"tipo\":\"ESTUDANTE\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("DOCUMENTO_OBRIGATORIO")));
        // CPF invalido
        enviar(post("/api/v1/pessoas"), admin,
                "{\"nomeCompleto\":\"CPF ruim\",\"cpf\":\"123.456.789-00\",\"tipo\":\"ESTUDANTE\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("CPF_INVALIDO")));
        // CPF duplicado (com e sem mascara)
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());
        String formatado = cpf.substring(0, 3) + "." + cpf.substring(3, 6) + "." + cpf.substring(6, 9) + "-"
                + cpf.substring(9);
        Long id = id(enviar(post("/api/v1/pessoas"), admin,
                "{\"nomeCompleto\":\"Com CPF\",\"cpf\":\"" + formatado + "\",\"tipo\":\"MEMBRO_OUVINTE\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cpf", is(formatado))));
        enviar(post("/api/v1/pessoas"), admin, "{\"nomeCompleto\":\"Dup\",\"cpf\":\"" + cpf + "\",\"tipo\":\"ESTUDANTE\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("CPF_DUPLICADO")));

        // listagem mascara o CPF; busca por CPF funciona
        mvc.perform(get("/api/v1/pessoas").param("termo", formatado).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id", is(id.intValue())))
                .andExpect(jsonPath("$.content[0].cpfMascarado", startsWith("***.")))
                .andExpect(jsonPath("$.content[0].cpf").doesNotExist());
        mvc.perform(get("/api/v1/pessoas/documento").param("cpf", cpf).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(id.intValue())));
    }

    // ---------------- Vinculos ----------------

    @Test
    void diretoriaCompletaDeixaStatusOkERegrasDeCargo() throws Exception {
        Long comissao = novaComissao(admin);
        Long presidente = advogado(admin);
        vincular(admin, comissao, presidente, "PRESIDENTE").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("APROVADO")))
                .andExpect(jsonPath("$.origem", is("MANUAL")));

        // segundo presidente
        vincular(admin, comissao, advogado(admin), "PRESIDENTE")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("CARGO_OCUPADO")));
        // mesma pessoa duas vezes
        vincular(admin, comissao, presidente, "MEMBRO")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("PESSOA_JA_NA_COMISSAO")));
        // estudante como membro
        Long estudante = pessoaComCpf(admin, "ESTUDANTE");
        vincular(admin, comissao, estudante, "MEMBRO")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("CARGO_INCOMPATIVEL")));
        vincular(admin, comissao, estudante, "ESTUDANTE").andExpect(status().isCreated());
        vincular(admin, comissao, pessoaComCpf(admin, "MEMBRO_OUVINTE"), "OUVINTE").andExpect(status().isCreated());
        vincular(admin, comissao, advogado(admin), "MEMBRO").andExpect(status().isCreated());

        vincular(admin, comissao, advogado(admin), "VICE_PRESIDENTE").andExpect(status().isCreated());
        vincular(admin, comissao, advogado(admin), "SECRETARIO_GERAL").andExpect(status().isCreated());
        Long adjunto = id(vincular(admin, comissao, advogado(admin), "SECRETARIO_ADJUNTO")
                .andExpect(status().isCreated()));

        obter("/api/v1/comissoes/" + comissao, admin)
                .andExpect(jsonPath("$.statusDiretoria", is("OK")))
                .andExpect(jsonPath("$.contagem.totalAdvogados", is(5)))
                .andExpect(jsonPath("$.contagem.cargosDiretoriaPreenchidos", is(4)))
                .andExpect(jsonPath("$.contagem.cargosDiretoriaVagos", is(0)))
                .andExpect(jsonPath("$.contagem.membrosSemCargo", is(1)))
                .andExpect(jsonPath("$.contagem.estudantesEOuvintes", is(2)))
                .andExpect(jsonPath("$.contagem.totalGeral", is(7)));

        mvc.perform(get("/api/v1/comissoes/" + comissao + "/vinculos").param("grupo", "DIRETORIA")
                .header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.page.totalElements", is(4)));

        // remover um cargo -> FALTA_INTEGRANTES
        mvc.perform(delete("/api/v1/vinculos/" + adjunto).header("Authorization", "Bearer " + admin))
                .andExpect(status().isNoContent());
        obter("/api/v1/comissoes/" + comissao, admin)
                .andExpect(jsonPath("$.statusDiretoria", is("FALTA_INTEGRANTES")))
                .andExpect(jsonPath("$.contagem.cargosDiretoriaVagos", is(1)));

        // SEM_CONTATO manual nao e sobrescrito
        enviar(patch("/api/v1/comissoes/" + comissao + "/status-diretoria"), admin,
                "{\"automatico\":false,\"statusDiretoria\":\"SEM_CONTATO\"}")
                .andExpect(jsonPath("$.statusDiretoria", is("SEM_CONTATO")))
                .andExpect(jsonPath("$.statusDiretoriaManual", is(true)));
        vincular(admin, comissao, advogado(admin), "SECRETARIO_ADJUNTO").andExpect(status().isCreated());
        obter("/api/v1/comissoes/" + comissao, admin).andExpect(jsonPath("$.statusDiretoria", is("SEM_CONTATO")));
        enviar(patch("/api/v1/comissoes/" + comissao + "/status-diretoria"), admin, "{\"automatico\":true}")
                .andExpect(jsonPath("$.statusDiretoria", is("OK")));
    }

    @Test
    void trocarCargoRespeitaUnicidadeEFichaMostraComissoes() throws Exception {
        Long c1 = novaComissao(admin);
        Long c2 = novaComissao(admin);
        Long pessoa = advogado(admin);
        Long outro = advogado(admin);
        vincular(admin, c1, outro, "PRESIDENTE").andExpect(status().isCreated());
        Long v = id(vincular(admin, c1, pessoa, "MEMBRO").andExpect(status().isCreated()));
        vincular(admin, c2, pessoa, "PRESIDENTE").andExpect(status().isCreated());

        enviar(put("/api/v1/vinculos/" + v), admin, "{\"cargo\":\"PRESIDENTE\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("CARGO_OCUPADO")));
        enviar(put("/api/v1/vinculos/" + v), admin, "{\"cargo\":\"VICE_PRESIDENTE\",\"statusContato\":\"OK\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cargo", is("VICE_PRESIDENTE")))
                .andExpect(jsonPath("$.statusContato", is("OK")));

        obter("/api/v1/pessoas/" + pessoa + "/vinculos", admin)
                .andExpect(jsonPath("$.length()", is(2)))
                .andExpect(jsonPath("$[*].cargo", hasItem("PRESIDENTE")))
                .andExpect(jsonPath("$[*].cargo", hasItem("VICE_PRESIDENTE")));

        // pessoa com vinculo ativo nao pode virar estudante nem ser inativada
        enviar(put("/api/v1/pessoas/" + pessoa), admin, "{\"nomeCompleto\":\"Virou estudante\",\"cpf\":\""
                + CpfUtilsTest.gerar(SEQ.incrementAndGet()) + "\",\"tipo\":\"ESTUDANTE\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("CARGO_INCOMPATIVEL")));
        enviar(patch("/api/v1/pessoas/" + pessoa + "/status"), admin, "{\"ativo\":false}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("PESSOA_COM_VINCULOS")));
    }

    // ---------------- Escopo ----------------

    @Test
    void gestorDeOutraUnidadeNaoVeComissoesNemPessoasDaCeilandia() throws Exception {
        String gestorCei = token(GESTOR_CEI, SENHA);
        String gestorOutra = token(GESTOR_OUTRA, SENHA);

        Long comissao = novaComissao(gestorCei);
        Long pessoa = advogado(gestorCei);
        vincular(gestorCei, comissao, pessoa, "MEMBRO").andExpect(status().isCreated());

        obter("/api/v1/unidades/" + ceilandia.getId() + "/comissoes", gestorOutra).andExpect(status().isForbidden());
        obter("/api/v1/comissoes/" + comissao, gestorOutra).andExpect(status().isForbidden());
        obter("/api/v1/comissoes/" + comissao + "/vinculos", gestorOutra).andExpect(status().isForbidden());
        obter("/api/v1/pessoas/" + pessoa, gestorOutra).andExpect(status().isForbidden());
        vincular(gestorOutra, comissao, advogado(gestorOutra), "MEMBRO").andExpect(status().isForbidden());

        // o gestor da Ceilandia ve a pessoa e a comissao
        obter("/api/v1/pessoas/" + pessoa, gestorCei).andExpect(status().isOk());
        obter("/api/v1/unidades/" + ceilandia.getId() + "/comissoes", gestorCei).andExpect(status().isOk());
    }
}
