package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.PessoaRepository;
import com.nexordem.repository.TipoPessoaRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.utils.CpfUtilsTest;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InscricaoIntegrationTest {

    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime() % 100_000_000L + 300_000_000L);
    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR_CEI = "gestor.cei.f4@teste.local";
    private static final String GESTOR_OUTRA = "gestor.outra.f4@teste.local";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PessoaRepository pessoaRepository;
    @Autowired
    private TipoPessoaRepository tipoPessoaRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Unidade ceilandia;
    private Unidade outra;
    private String gestorCei;
    private String gestorOutra;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        Unidade sede = unidadeRepository.findAll().stream().filter(u -> u.getTipo() == TipoUnidade.SEDE).findFirst()
                .orElseThrow();
        outra = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Gama F4")).findFirst()
                .orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setNome("Gama F4");
                    u.setTipo(TipoUnidade.SUBSECAO);
                    u.setUnidadePai(sede);
                    return unidadeRepository.save(u);
                });
        criarGestor(GESTOR_CEI, ceilandia);
        criarGestor(GESTOR_OUTRA, outra);
        gestorCei = token(GESTOR_CEI);
        gestorOutra = token(GESTOR_OUTRA);
    }

    // ------------------------------------------------------------------ testes

    @Test
    void formularioPublicoNaoExigeLoginEListaSoComissoesAtivas() throws Exception {
        Long comissao = novaComissao(gestorCei, ceilandia);
        Long inativa = novaComissao(gestorCei, ceilandia);
        enviar(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                "/api/v1/comissoes/" + inativa + "/status"), gestorCei, "{\"ativo\":false}").andExpect(status().isOk());

        mvc.perform(get("/api/v1/publico/unidades")).andExpect(status().isOk());
        String json = mvc.perform(get("/api/v1/publico/unidades/" + ceilandia.getId() + "/comissoes"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[*].id");
        assertThat(ids).contains(comissao.intValue()).doesNotContain(inativa.intValue());
    }

    @Test
    void inscricaoCriaPendenteSemDuplicarEExigeConsentimento() throws Exception {
        Long comissao = novaComissao(gestorCei, ceilandia);
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());

        inscrever(cpf, "ESTUDANTE", null, comissao, true).andExpect(status().isCreated())
                .andExpect(jsonPath("$.mensagem").exists());
        inscrever(cpf, "ESTUDANTE", null, comissao, true).andExpect(status().isCreated());

        obter("/api/v1/inscricoes?comissaoId=" + comissao, gestorCei)
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].status", is("PENDENTE")))
                .andExpect(jsonPath("$.content[0].cargo", is("ESTUDANTE")))
                .andExpect(jsonPath("$.content[0].origem", is("FORMULARIO")))
                .andExpect(jsonPath("$.content[0].unidadeNome", is("Ceilândia")));

        inscrever(CpfUtilsTest.gerar(SEQ.incrementAndGet()), "ESTUDANTE", null, comissao, false)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("CONSENTIMENTO_OBRIGATORIO")));
        inscrever("11111111111", "ESTUDANTE", null, comissao, true)
                .andExpect(jsonPath("$.codigo", is("CPF_INVALIDO")));
        inscrever(CpfUtilsTest.gerar(SEQ.incrementAndGet()), "ADVOGADO", null, comissao, true)
                .andExpect(jsonPath("$.codigo", is("OAB_OBRIGATORIA")));
        Long deOutraUnidade = novaComissao(gestorOutra, outra);
        inscrever(CpfUtilsTest.gerar(SEQ.incrementAndGet()), "ESTUDANTE", null, deOutraUnidade, true)
                .andExpect(jsonPath("$.codigo", is("COMISSAO_INVALIDA")));
    }

    @Test
    void honeypotRespondeSucessoSemGravar() throws Exception {
        Long comissao = novaComissao(gestorCei, ceilandia);
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());
        mvc.perform(post("/api/v1/publico/inscricoes").contentType(MediaType.APPLICATION_JSON)
                .content(corpo(cpf, "ESTUDANTE", null, comissao, true).replace("\"site\":\"\"", "\"site\":\"http://x\"")))
                .andExpect(status().isCreated());
        assertThat(pessoaRepository.findByEmpresaIdAndCpf(1L, cpf)).isEmpty();
    }

    @Test
    void inscricaoDeAdvogadoJaCadastradoPelaOabCompletaOCpfSemSobrescreverNome() throws Exception {
        Long comissao = novaComissao(gestorCei, ceilandia);
        String oab = String.valueOf(SEQ.incrementAndGet());
        Long pessoa = id(enviar(post("/api/v1/pessoas"), gestorCei, "{\"nomeCompleto\":\"Nome Original " + oab
                + "\",\"oabNumero\":\"" + oab + "\",\"tipo\":\"ADVOGADO\"}").andExpect(status().isCreated()));
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());

        inscrever(cpf, "ADVOGADO", oab, comissao, true).andExpect(status().isCreated());

        obter("/api/v1/pessoas/" + pessoa, gestorCei)
                .andExpect(jsonPath("$.nomeCompleto", is("Nome Original " + oab)))
                .andExpect(jsonPath("$.email", is("form@teste.local")));
        assertThat(pessoaRepository.findById(pessoa).orElseThrow().getCpf()).isEqualTo(cpf);

        // outro CPF tentando usar a mesma OAB: nao confere
        inscrever(CpfUtilsTest.gerar(SEQ.incrementAndGet()), "ADVOGADO", oab, comissao, true)
                .andExpect(jsonPath("$.codigo", is("DADOS_NAO_CONFEREM")));
    }

    @Test
    void aprovarERejeitarComRegrasDeCargo() throws Exception {
        Long comissao = novaComissao(gestorCei, ceilandia);
        Long v1 = pendente(comissao, "ADVOGADO");
        Long v2 = pendente(comissao, "ADVOGADO");
        Long v3 = pendente(comissao, "ESTUDANTE");

        enviar(post("/api/v1/vinculos/" + v1 + "/aprovar"), gestorCei, "{\"cargo\":\"PRESIDENTE\",\"statusContato\":\"OK\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("APROVADO")))
                .andExpect(jsonPath("$.cargo", is("PRESIDENTE")))
                .andExpect(jsonPath("$.aprovadoPorNome", is("Gestor " + GESTOR_CEI)));
        enviar(post("/api/v1/vinculos/" + v1 + "/aprovar"), gestorCei, "{}")
                .andExpect(jsonPath("$.codigo", is("INSCRICAO_NAO_PENDENTE")));
        enviar(post("/api/v1/vinculos/" + v2 + "/aprovar"), gestorCei, "{\"cargo\":\"PRESIDENTE\"}")
                .andExpect(jsonPath("$.codigo", is("CARGO_OCUPADO")));
        enviar(post("/api/v1/vinculos/" + v3 + "/aprovar"), gestorCei, "{\"cargo\":\"MEMBRO\"}")
                .andExpect(jsonPath("$.codigo", is("CARGO_INCOMPATIVEL")));
        enviar(post("/api/v1/vinculos/" + v3 + "/rejeitar"), gestorCei, "{\"motivo\":\"Fora do perfil\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REJEITADO")))
                .andExpect(jsonPath("$.observacoes", is("Motivo da rejeição: Fora do perfil")));

        obter("/api/v1/comissoes/" + comissao, gestorCei)
                .andExpect(jsonPath("$.contagem.cargosDiretoriaPreenchidos", is(1)));
        // gestor de outra unidade nao aprova nem enxerga
        enviar(post("/api/v1/vinculos/" + v2 + "/aprovar"), gestorOutra, "{}").andExpect(status().isForbidden());
        obter("/api/v1/inscricoes?comissaoId=" + comissao, gestorOutra)
                .andExpect(jsonPath("$.page.totalElements", is(0)));
        obter("/api/v1/inscricoes?unidadeId=" + ceilandia.getId(), gestorOutra).andExpect(status().isForbidden());
    }

    @Test
    void aprovacaoEmLoteProcessaCadaItemSeparadamente() throws Exception {
        Long comissao = novaComissao(gestorCei, ceilandia);
        Long a = pendente(comissao, "ADVOGADO");
        Long b = pendente(comissao, "ESTUDANTE");
        Long deOutra = pendente(novaComissao(gestorOutra, outra), "ADVOGADO", outra);

        enviar(post("/api/v1/inscricoes/aprovar-lote"), gestorCei,
                "{\"ids\":[" + a + "," + b + "," + deOutra + ",999999999]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processados", hasSize(2)))
                .andExpect(jsonPath("$.falhas", hasSize(2)))
                .andExpect(jsonPath("$.falhas[0].codigo", is("ACESSO_NEGADO")))
                .andExpect(jsonPath("$.falhas[1].codigo", is("NAO_ENCONTRADO")));

        Long c = pendente(comissao, "ESTUDANTE");
        enviar(post("/api/v1/inscricoes/rejeitar-lote"), gestorCei, "{\"ids\":[" + c + "," + a + "],\"motivo\":\"x\"}")
                .andExpect(jsonPath("$.processados", hasSize(1)))
                .andExpect(jsonPath("$.falhas[0].codigo", is("INSCRICAO_NAO_PENDENTE")));
    }

    @Test
    void cadastroImportadoSemDocumentoPodeSerEditado() throws Exception {
        Pessoa p = new Pessoa();
        p.setEmpresa(EmpresasTeste.oabdf());
        p.setNomeCompleto("Ouvinte Sem Documento " + SEQ.incrementAndGet());
        p.setTipo(tipoPessoaRepository.findByEmpresaIdAndCodigo(1L, "MEMBRO_OUVINTE").orElseThrow());
        p.setOabUf("DF");
        pessoaRepository.save(p);

        enviar(put("/api/v1/pessoas/" + p.getId()), gestorCei, "{\"nomeCompleto\":\"" + p.getNomeCompleto()
                + "\",\"tipo\":\"MEMBRO_OUVINTE\",\"telefone\":\"61999990000\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefone", is("61999990000")));
        // novo cadastro continua exigindo documento
        enviar(post("/api/v1/pessoas"), gestorCei, "{\"nomeCompleto\":\"Sem doc\",\"tipo\":\"MEMBRO_OUVINTE\"}")
                .andExpect(jsonPath("$.codigo", is("DOCUMENTO_OBRIGATORIO")));
    }

    // ------------------------------------------------------------------ apoio

    private Long pendente(Long comissao, String tipo) throws Exception {
        return pendente(comissao, tipo, ceilandia);
    }

    private Long pendente(Long comissao, String tipo, Unidade unidade) throws Exception {
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());
        String oab = "ADVOGADO".equals(tipo) ? String.valueOf(SEQ.incrementAndGet()) : null;
        mvc.perform(post("/api/v1/publico/inscricoes").contentType(MediaType.APPLICATION_JSON)
                .content(corpo(cpf, tipo, oab, comissao, true).replace("\"unidadeId\":" + ceilandia.getId(),
                        "\"unidadeId\":" + unidade.getId())))
                .andExpect(status().isCreated());
        Long pessoa = pessoaRepository.findByEmpresaIdAndCpf(1L, cpf).orElseThrow().getId();
        String token = unidade.getId().equals(ceilandia.getId()) ? gestorCei : gestorOutra;
        String json = obter("/api/v1/inscricoes?comissaoId=" + comissao + "&size=100", token).andReturn()
                .getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$.content[?(@.pessoaId == " + pessoa + ")].id");
        return ids.get(0).longValue();
    }

    private String corpo(String cpf, String tipo, String oab, Long comissao, boolean consentimento) {
        return "{\"nomeCompleto\":\"Inscrito " + cpf + "\",\"cpf\":\"" + cpf + "\",\"tipo\":\"" + tipo + "\","
                + (oab == null ? "" : "\"oabNumero\":\"" + oab + "\",")
                + "\"email\":\"form@teste.local\",\"telefone\":\"(61) 98888-7777\",\"unidadeId\":" + ceilandia.getId()
                + ",\"comissaoIds\":[" + comissao + "],\"consentimento\":" + consentimento + ",\"site\":\"\"}";
    }

    private ResultActions inscrever(String cpf, String tipo, String oab, Long comissao, boolean consentimento)
            throws Exception {
        return mvc.perform(post("/api/v1/publico/inscricoes").contentType(MediaType.APPLICATION_JSON)
                .content(corpo(cpf, tipo, oab, comissao, consentimento)));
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

    private String token(String email) throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + SENHA + "\"}"))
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

    private Long novaComissao(String token, Unidade unidade) throws Exception {
        return id(enviar(post("/api/v1/unidades/" + unidade.getId() + "/comissoes"), token,
                "{\"nome\":\"Comissão " + UUID.randomUUID().toString().substring(0, 8) + "\"}")
                .andExpect(status().isCreated()));
    }
}
