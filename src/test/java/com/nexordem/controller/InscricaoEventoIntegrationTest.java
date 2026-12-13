package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.dto.DadosParticipanteDTO;
import com.nexordem.dto.InscricaoPublicaEventoDTO;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.service.InscricaoPublicaEventoService;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "api.arquivos.diretorio=target/arquivos-teste", "api.eventos.consulta.limite=1000",
        "api.eventos.simulacao.limite=1000" })
class InscricaoEventoIntegrationTest {

    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR_CEI = "gestor.cei.insc@teste.local";
    private static final String GESTOR_OUTRA = "gestor.outra.insc@teste.local";
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private InscricaoPublicaEventoService publico;

    private Unidade ceilandia;
    private String gestor;
    private String gestorOutra;
    private String admin;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        Unidade sede = unidadeRepository.findAll().stream().filter(u -> u.getTipo() == TipoUnidade.SEDE).findFirst()
                .orElseThrow();
        Unidade outra = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Sobradinho Insc"))
                .findFirst().orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setNome("Sobradinho Insc");
                    u.setTipo(TipoUnidade.SUBSECAO);
                    u.setUnidadePai(sede);
                    return unidadeRepository.save(u);
                });
        criarGestor(GESTOR_CEI, ceilandia);
        criarGestor(GESTOR_OUTRA, outra);
        gestor = token(GESTOR_CEI, SENHA);
        gestorOutra = token(GESTOR_OUTRA, SENHA);
        admin = token("admin@teste.local", "SenhaAdminTeste#1");
    }

    // ------------------------------------------------------------------

    @Test
    void fluxoPublicoPagoComComprovanteDePix() throws Exception {
        Evento ev = eventoPublicado("100.00", null, false);
        Long advogado = categoria("ADVOGADO");

        mvc.perform(get("/api/v1/publico/eventos/" + ev.slug())).andExpect(status().isOk())
                .andExpect(jsonPath("$.inscricoesAbertas", is(true)))
                .andExpect(jsonPath("$.unidadeId", is(ceilandia.getId().intValue())))
                .andExpect(jsonPath("$.valorAtual", is(100.0)));
        mvc.perform(get("/api/v1/publico/eventos")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.slug == '" + ev.slug() + "')]", hasSize(1)));
        mvc.perform(post("/api/v1/publico/eventos/" + ev.slug() + "/simular-preco")
                .contentType(MediaType.APPLICATION_JSON).content("{\"categoriaId\":" + advogado + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valorFinal", is(100.0)));

        String cpf = cpf();
        String resp = inscreverPublico(ev.slug(), cpf, advogado, "\"oabNumero\":\"" + numeroOab() + "\"", null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDENTE_PAGAMENTO")))
                .andExpect(jsonPath("$.codigo", startsWith("EVT-")))
                .andExpect(jsonPath("$.instrucoesPagamento", is("PIX: chave@teste")))
                .andReturn().getResponse().getContentAsString();
        String codigo = JsonPath.read(resp, "$.codigo");

        // mesma pessoa de novo
        inscreverPublico(ev.slug(), cpf, advogado, "\"oabNumero\":\"" + numeroOab() + "\"", null)
                .andExpect(status().isUnprocessableEntity());
        // consulta exige o CPF certo
        consulta("/consulta", codigo, cpf()).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("INSCRICAO_NAO_ENCONTRADA")));
        consulta("/consulta", codigo, cpf).andExpect(status().isOk())
                .andExpect(jsonPath("$.podeEnviarPagamento", is(true)));

        // participante envia o PIX; a equipe confere e confirma
        mvc.perform(multipart("/api/v1/publico/inscricoes-evento/pagamento")
                .file(new MockMultipartFile("dados", "", "application/json",
                        ("{\"codigo\":\"" + codigo + "\",\"cpf\":\"" + cpf + "\"}").getBytes()))
                .file(new MockMultipartFile("arquivo", "pix.png", "image/png", PNG)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pagamentos[0].status", is("PENDENTE")));

        Long id = idInscricao(ev.id(), codigo);
        obter("/api/v1/eventos/" + ev.id() + "/inscricoes", gestorOutra).andExpect(status().isForbidden());
        String detalhe = obter("/api/v1/eventos/" + ev.id() + "/inscricoes/" + id, gestor)
                .andExpect(status().isOk()).andExpect(jsonPath("$.pagamentos", hasSize(1)))
                .andReturn().getResponse().getContentAsString();
        Number pagamentoId = JsonPath.read(detalhe, "$.pagamentos[0].id");
        mvc.perform(get("/api/v1/eventos/" + ev.id() + "/inscricoes/" + id + "/pagamentos/" + pagamentoId
                + "/comprovante").header("Authorization", "Bearer " + gestor)).andExpect(status().isOk());
        enviar(post("/api/v1/eventos/" + ev.id() + "/inscricoes/" + id + "/pagamentos/" + pagamentoId + "/confirmar"),
                gestor, "").andExpect(status().isOk()).andExpect(jsonPath("$.status", is("CONFIRMADA")));

        // estorno volta para pendente
        enviar(post("/api/v1/eventos/" + ev.id() + "/inscricoes/" + id + "/pagamentos/" + pagamentoId + "/estornar"),
                gestor, "{\"motivo\":\"Pagamento em duplicidade\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PENDENTE_PAGAMENTO")));
    }

    @Test
    void listaDeEsperaEPromocaoAoCancelar() throws Exception {
        Evento ev = eventoPublicado(null, 1, true);
        Long geral = categoria("PUBLICO_GERAL");
        String a = codigo(inscreverPublico(ev.slug(), cpf(), geral, null, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("CONFIRMADA"))));
        String cpfB = cpf();
        String b = codigo(inscreverPublico(ev.slug(), cpfB, geral, null, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("LISTA_ESPERA")))
                .andExpect(jsonPath("$.posicaoListaEspera", is(1))));

        enviar(post("/api/v1/eventos/" + ev.id() + "/inscricoes/" + idInscricao(ev.id(), a) + "/cancelar"), gestor,
                "{\"motivo\":\"Desistiu\"}").andExpect(status().isOk()).andExpect(jsonPath("$.status", is("CANCELADA")));
        consulta("/consulta", b, cpfB).andExpect(jsonPath("$.status", is("CONFIRMADA")));

        obter("/api/v1/eventos/" + ev.id() + "/inscricoes/resumo", gestor)
                .andExpect(jsonPath("$.CONFIRMADA", is(1))).andExpect(jsonPath("$.CANCELADA", is(1)));
    }

    @Test
    void comprovanteDeCategoriaECupomComLimite() throws Exception {
        Evento ev = eventoPublicado("50.00", null, false);
        Long estudante = categoria("ESTUDANTE");
        Long geral = categoria("PUBLICO_GERAL");
        enviar(post("/api/v1/eventos/" + ev.id() + "/regras-desconto"), gestor,
                "{\"nome\":\"Estudante isento\",\"tipo\":\"ISENCAO\",\"criterio\":\"CATEGORIA\",\"categoriaId\":"
                        + estudante + "}").andExpect(status().isCreated());
        enviar(post("/api/v1/eventos/" + ev.id() + "/regras-desconto"), gestor,
                "{\"nome\":\"Convite\",\"tipo\":\"ISENCAO\",\"criterio\":\"CUPOM\",\"codigoCupom\":\"CONVITE\","
                        + "\"limiteUsos\":1}").andExpect(status().isCreated());

        // estudante: isento, mas precisa do comprovante aprovado
        String e = codigo(inscreverPublico(ev.slug(), cpf(), estudante, null, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDENTE_APROVACAO")))
                .andExpect(jsonPath("$.valorFinal", is(0.0))));
        Long idE = idInscricao(ev.id(), e);
        enviar(post("/api/v1/eventos/" + ev.id() + "/inscricoes/" + idE + "/comprovante/aprovar"), gestor, "")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status", is("CONFIRMADA")));

        // cupom com 1 uso: o segundo nao consegue, ate o primeiro cancelar
        String cpfA = cpf();
        String a = codigo(inscreverPublico(ev.slug(), cpfA, geral, null, "CONVITE").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("CONFIRMADA"))));
        String cpfB = cpf();
        inscreverPublico(ev.slug(), cpfB, geral, null, "convite").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("CUPOM_INVALIDO")));
        consulta("/cancelar", a, cpfA).andExpect(status().isOk()).andExpect(jsonPath("$.status", is("CANCELADA")));
        inscreverPublico(ev.slug(), cpfB, geral, null, "CONVITE").andExpect(status().isCreated())
                .andExpect(jsonPath("$.isento", is(true)));
    }

    @Test
    void capacidadeNaoEstouraComInscricoesSimultaneas() throws Exception {
        Evento ev = eventoPublicado(null, 3, false);
        Long geral = categoria("PUBLICO_GERAL");
        int tentativas = 10;
        ExecutorService pool = Executors.newFixedThreadPool(tentativas);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<String>> resultados = new ArrayList<>();
        for (int k = 0; k < tentativas; k++) {
            String cpf = cpf();
            Callable<String> tarefa = () -> {
                largada.await();
                try {
                    publico.inscrever(ev.slug(), new InscricaoPublicaEventoDTO(
                            new DadosParticipanteDTO("Pessoa " + cpf, cpf, cpf + "@teste.local", null, null, null),
                            geral, null, null, true, null, null), null, "127.0.0.1");
                    return "OK";
                } catch (NegocioException e) {
                    return e.getCodigo();
                }
            };
            resultados.add(pool.submit(tarefa));
        }
        largada.countDown();
        List<String> codigos = new ArrayList<>();
        for (Future<String> f : resultados) {
            codigos.add(f.get());
        }
        pool.shutdown();
        assertThat(codigos.stream().filter("OK"::equals).count()).isEqualTo(3);
        assertThat(codigos.stream().filter("VAGAS_ESGOTADAS"::equals).count()).isEqualTo(tentativas - 3);
    }

    @Test
    void importacaoManualECancelamentoDoEvento() throws Exception {
        Evento ev = eventoPublicado(null, null, false);
        Long geral = categoria("PUBLICO_GERAL");

        // manual
        enviar(post("/api/v1/eventos/" + ev.id() + "/inscricoes"), gestor,
                "{\"participante\":{\"nomeCompleto\":\"Manual Teste\",\"cpf\":\"" + cpf()
                        + "\",\"email\":\"manual@teste.local\"},\"categoriaId\":" + geral + "}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.origem", is("MANUAL")))
                .andExpect(jsonPath("$.status", is("CONFIRMADA")));

        // planilha: 2 boas, 1 com CPF invalido
        byte[] xlsx;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("Inscritos");
            String[][] linhas = { { "Nome", "CPF", "E-mail", "Categoria" },
                    { "Ana Planilha", cpf(), "ana@teste.local", "Público geral" },
                    { "Bia Planilha", cpf(), "bia@teste.local", "PUBLICO_GERAL" },
                    { "Caio Planilha", "111.111.111-11", "caio@teste.local", "PUBLICO_GERAL" } };
            for (int r = 0; r < linhas.length; r++) {
                Row row = s.createRow(r);
                for (int c = 0; c < linhas[r].length; c++) {
                    row.createCell(c).setCellValue(linhas[r][c]);
                }
            }
            wb.write(out);
            xlsx = out.toByteArray();
        }
        mvc.perform(multipart("/api/v1/eventos/" + ev.id() + "/inscricoes/importar")
                .file(new MockMultipartFile("arquivo", "inscritos.xlsx", "application/octet-stream", xlsx))
                .header("Authorization", "Bearer " + gestor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.criadas", is(2)))
                .andExpect(jsonPath("$.falhas", hasSize(1)))
                .andExpect(jsonPath("$.falhas[0].motivo", is("CPF inválido.")));

        mvc.perform(get("/api/v1/eventos/" + ev.id() + "/inscricoes/exportar").header("Authorization",
                "Bearer " + gestor)).andExpect(status().isOk());

        // cancelar o evento cancela as inscricoes
        enviar(post("/api/v1/eventos/" + ev.id() + "/cancelar"), gestor, "{\"motivo\":\"Chuva\"}")
                .andExpect(status().isOk());
        obter("/api/v1/eventos/" + ev.id() + "/inscricoes/resumo", gestor)
                .andExpect(jsonPath("$.CANCELADA", is(3))).andExpect(jsonPath("$.CONFIRMADA", is(0)));
        mvc.perform(get("/api/v1/publico/eventos/" + ev.slug())).andExpect(status().isOk())
                .andExpect(jsonPath("$.inscricoesAbertas", is(false)));
    }

    @Test
    void perguntasDoFormularioSaoValidadas() throws Exception {
        Evento ev = eventoPublicado(null, null, false);
        Long geral = categoria("PUBLICO_GERAL");
        Long camiseta = id(enviar(post("/api/v1/eventos/" + ev.id() + "/perguntas"), gestor,
                "{\"rotulo\":\"Tamanho da camiseta\",\"tipo\":\"SELECAO\",\"opcoes\":[\"P\",\"M\",\"G\"],"
                        + "\"obrigatoria\":true}").andExpect(status().isCreated()));
        enviar(post("/api/v1/eventos/" + ev.id() + "/perguntas"), gestor,
                "{\"rotulo\":\"Cor\",\"tipo\":\"SELECAO\",\"opcoes\":[\"Azul\"]}")
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/publico/eventos/" + ev.slug())).andExpect(jsonPath("$.perguntas", hasSize(1)));

        inscreverComRespostas(ev.slug(), geral, "{}").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("RESPOSTA_OBRIGATORIA")));
        inscreverComRespostas(ev.slug(), geral, "{\"" + camiseta + "\":\"XG\"}")
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("RESPOSTA_INVALIDA")));
        String codigo = codigo(inscreverComRespostas(ev.slug(), geral, "{\"" + camiseta + "\":\"M\"}")
                .andExpect(status().isCreated()));
        obter("/api/v1/eventos/" + ev.id() + "/inscricoes/" + idInscricao(ev.id(), codigo), gestor)
                .andExpect(jsonPath("$.respostas[0].resposta", is("M")));
    }

    private ResultActions inscreverComRespostas(String slug, Long categoriaId, String respostas) throws Exception {
        String cpf = cpf();
        String dados = """
                {"participante":{"nomeCompleto":"Participante %s","cpf":"%s","email":"%s@teste.local"},
                 "categoriaId":%d,"respostas":%s,"aceiteLgpd":true}""".formatted(cpf, cpf, cpf, categoriaId, respostas);
        return mvc.perform(multipart("/api/v1/publico/eventos/" + slug + "/inscricoes")
                .file(new MockMultipartFile("dados", "", "application/json", dados.getBytes())));
    }

    @Test
    void rascunhoNaoApareceNoPublico() throws Exception {
        String json = obter("/api/v1/eventos/" + criarEvento(null, null, false), gestor).andReturn().getResponse()
                .getContentAsString();
        String slug = JsonPath.read(json, "$.slug");
        mvc.perform(get("/api/v1/publico/eventos/" + slug)).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------

    record Evento(Long id, String slug) {
    }

    private Evento eventoPublicado(String valor, Integer capacidade, boolean listaEspera) throws Exception {
        Long id = criarEvento(valor, capacidade, listaEspera);
        String json = enviar(post("/api/v1/eventos/" + id + "/publicar"), gestor, "").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new Evento(id, JsonPath.read(json, "$.slug"));
    }

    private Long criarEvento(String valor, Integer capacidade, boolean listaEspera) throws Exception {
        LocalDateTime inicio = LocalDateTime.now().plusDays(30).withNano(0);
        String json = """
                {"unidadeId":%d,"titulo":"Evento %s","tipo":"PALESTRA","modalidade":"PRESENCIAL",
                 "dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,"capacidade":%s,
                 "permiteListaEspera":%s,"gratuito":%s,"valorBase":%s,"instrucoesPagamento":"PIX: chave@teste",
                 "horasLimiteCancelamento":24,"frequenciaMinimaCertificado":75,"publico":true}"""
                .formatted(ceilandia.getId(), UUID.randomUUID().toString().substring(0, 8), inicio,
                        inicio.plusHours(4), capacidade, listaEspera, valor == null, valor);
        return id(enviar(post("/api/v1/eventos"), gestor, json).andExpect(status().isCreated()));
    }

    private ResultActions inscreverPublico(String slug, String cpf, Long categoriaId, String extraParticipante,
            String cupom) throws Exception {
        String dados = """
                {"participante":{"nomeCompleto":"Participante %s","cpf":"%s","email":"%s@teste.local",
                 "telefone":"61999990000"%s},"categoriaId":%d,"cupom":%s,"aceiteLgpd":true}"""
                .formatted(cpf, cpf, cpf, extraParticipante == null ? "" : "," + extraParticipante, categoriaId,
                        cupom == null ? "null" : "\"" + cupom + "\"");
        return mvc.perform(multipart("/api/v1/publico/eventos/" + slug + "/inscricoes")
                .file(new MockMultipartFile("dados", "", "application/json", dados.getBytes())));
    }

    private ResultActions consulta(String acao, String codigo, String cpf) throws Exception {
        return mvc.perform(post("/api/v1/publico/inscricoes-evento" + acao).contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"" + codigo + "\",\"cpf\":\"" + cpf + "\"}"));
    }

    private Long idInscricao(Long eventoId, String codigo) throws Exception {
        String json = obter("/api/v1/eventos/" + eventoId + "/inscricoes?termo=" + codigo, gestor)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.content[0].id")).longValue();
    }

    private static String codigo(ResultActions r) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.codigo");
    }

    private Long categoria(String codigo) throws Exception {
        String json = obter("/api/v1/categorias-participante", admin).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.get(0).longValue();
    }

    private static String numeroOab() {
        return String.valueOf(ThreadLocalRandom.current().nextInt(100_000, 9_999_999));
    }

    /** CPF valido aleatorio. */
    static String cpf() {
        int[] d = new int[11];
        for (int i = 0; i < 9; i++) {
            d[i] = ThreadLocalRandom.current().nextInt(10);
        }
        for (int n = 9; n <= 10; n++) {
            int soma = 0;
            for (int i = 0; i < n; i++) {
                soma += d[i] * (n + 1 - i);
            }
            int r = (soma * 10) % 11;
            d[n] = r == 10 ? 0 : r;
        }
        StringBuilder sb = new StringBuilder();
        for (int x : d) {
            sb.append(x);
        }
        return sb.toString();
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
}
