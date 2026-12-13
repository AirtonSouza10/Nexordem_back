package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.Base64;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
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

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "api.arquivos.diretorio=target/arquivos-teste")
class EventoIntegrationTest {

    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime() % 100_000_000L);
    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR_CEI = "gestor.cei.ev1@teste.local";
    private static final String GESTOR_OUTRA = "gestor.outra.ev1@teste.local";
    /** PNG 1x1 valido. */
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

    private Unidade ceilandia;
    private String gestor;
    private String gestorOutra;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        Unidade sede = unidadeRepository.findAll().stream().filter(u -> u.getTipo() == TipoUnidade.SEDE).findFirst()
                .orElseThrow();
        Unidade outra = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Brazlândia EV"))
                .findFirst().orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setNome("Brazlândia EV");
                    u.setTipo(TipoUnidade.SUBSECAO);
                    u.setUnidadePai(sede);
                    return unidadeRepository.save(u);
                });
        criarGestor(GESTOR_CEI, ceilandia);
        criarGestor(GESTOR_OUTRA, outra);
        gestor = token(GESTOR_CEI, SENHA);
        gestorOutra = token(GESTOR_OUTRA, SENHA);
    }

    // ------------------------------------------------------------------

    @Test
    void gestorCriaEventoNoEscopoEOutroRecebe403() throws Exception {
        Long id = novoEvento(gestor, "Curso de Processo Civil");
        obter("/api/v1/eventos/" + id, gestor).andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("RASCUNHO")))
                .andExpect(jsonPath("$.slug", startsWith("curso-de-processo-civil")))
                .andExpect(jsonPath("$.papel", is("GESTAO")));

        obter("/api/v1/eventos/" + id, gestorOutra).andExpect(status().isForbidden());
        enviar(put("/api/v1/eventos/" + id), gestorOutra, evento("Invadido", ceilandia.getId()))
                .andExpect(status().isForbidden());
        obter("/api/v1/eventos?size=500", gestorOutra).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + id + ")]", hasSize(0)));
        obter("/api/v1/eventos?size=500", gestor).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + id + ")]", hasSize(1)));

        // gestor nao cria evento em unidade fora do escopo
        Long outraId = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Brazlândia EV"))
                .findFirst().orElseThrow().getId();
        enviar(post("/api/v1/eventos"), gestor, evento("Fora", outraId)).andExpect(status().isForbidden());
    }

    @Test
    void descricaoESlug() throws Exception {
        String slug = "evento-" + UUID.randomUUID().toString().substring(0, 8);
        String json = evento("Seminário", ceilandia.getId())
                .replace("\"descricao\":null", "\"descricao\":\"<p>Olá <b>mundo</b><script>alert(1)</script></p>\"")
                .replace("\"slug\":null", "\"slug\":\"" + slug + "\"");
        enviar(post("/api/v1/eventos"), gestor, json).andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug", is(slug)))
                .andExpect(jsonPath("$.descricao", is("<p>Olá <b>mundo</b></p>")));
        enviar(post("/api/v1/eventos"), gestor, json).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("SLUG_DUPLICADO")));

        // pago sem valor
        enviar(post("/api/v1/eventos"), gestor, evento("Pago", ceilandia.getId()).replace("\"gratuito\":true",
                "\"gratuito\":false")).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("VALOR_OBRIGATORIO")));
    }

    @Test
    void sessoesSomamCargaHorariaSalvoManual() throws Exception {
        Long id = novoEvento(gestor, "Curso com aulas");
        LocalDateTime d = LocalDateTime.now().plusDays(10).withHour(19).withMinute(0).withSecond(0).withNano(0);
        enviar(post("/api/v1/eventos/" + id + "/sessoes"), gestor, sessao("Aula 1", d, d.plusHours(2), null))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.cargaHoraria", is(120)));
        Long aula2 = id(enviar(post("/api/v1/eventos/" + id + "/sessoes"), gestor,
                sessao("Aula 2", d.plusDays(1), d.plusDays(1).plusHours(3), 150)).andExpect(status().isCreated()));
        obter("/api/v1/eventos/" + id, gestor).andExpect(jsonPath("$.cargaHorariaTotal", is(270)))
                .andExpect(jsonPath("$.totalSessoes", is(2)));

        mvc.perform(delete("/api/v1/eventos/" + id + "/sessoes/" + aula2).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isNoContent());
        obter("/api/v1/eventos/" + id, gestor).andExpect(jsonPath("$.cargaHorariaTotal", is(120)));

        enviar(put("/api/v1/eventos/" + id), gestor, evento("Curso com aulas", ceilandia.getId())
                .replace("\"cargaHorariaManual\":false", "\"cargaHorariaManual\":true")
                .replace("\"cargaHorariaTotal\":null", "\"cargaHorariaTotal\":480"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cargaHorariaTotal", is(480)));

        enviar(post("/api/v1/eventos/" + id + "/sessoes"), gestor, sessao("Errada", d, d.minusHours(1), null))
                .andExpect(status().isUnprocessableEntity());
        enviar(post("/api/v1/eventos/" + id + "/sessoes"), gestorOutra, sessao("Aula X", d, d.plusHours(1), null))
                .andExpect(status().isForbidden());
    }

    @Test
    void equipeReaproveitaPessoaEOrganizadorGanhaAcessoRestrito() throws Exception {
        Long id = novoEvento(gestor, "Congresso");
        Long outroEvento = novoEvento(gestor, "Outro evento");
        Long pessoa = advogado(gestor);

        Long palestra = id(enviar(post("/api/v1/eventos/" + id + "/equipe"), gestor,
                equipe(pessoa, "PALESTRANTE", null)).andExpect(status().isCreated()));
        enviar(post("/api/v1/eventos/" + id + "/equipe"), gestor, equipe(pessoa, "PALESTRANTE", null))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("EQUIPE_DUPLICADA")));
        enviar(post("/api/v1/eventos/" + id + "/equipe"), gestor, equipe(pessoa, "OUTRO", null))
                .andExpect(status().isUnprocessableEntity());

        // palestrante nao recebe acesso
        enviar(put("/api/v1/eventos/" + id + "/equipe/" + palestra + "/acesso"), gestor,
                "{\"email\":\"x" + SEQ.incrementAndGet() + "@teste.local\",\"senha\":\"Senha#123\"}")
                .andExpect(status().isUnprocessableEntity());

        // organizador recebe um usuario EQUIPE_EVENTO novo
        Long org = id(enviar(post("/api/v1/eventos/" + id + "/equipe"), gestor, equipe(pessoa, "ORGANIZADOR", null))
                .andExpect(status().isCreated()));
        String email = "org" + SEQ.incrementAndGet() + "@teste.local";
        enviar(put("/api/v1/eventos/" + id + "/equipe/" + org + "/acesso"), gestor,
                "{\"email\":\"" + email + "\",\"senha\":\"Senha#Org123\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.usuarioEmail", is(email)));

        String organizador = token(email, "Senha#Org123");
        obter("/api/v1/eventos?size=500", organizador).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id", is(id.intValue())))
                .andExpect(jsonPath("$.content[0].papel", is("ORGANIZADOR")));
        obter("/api/v1/eventos/" + id, organizador).andExpect(status().isOk());
        obter("/api/v1/eventos/" + id + "/equipe", organizador).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        obter("/api/v1/eventos/" + outroEvento, organizador).andExpect(status().isForbidden());
        enviar(put("/api/v1/eventos/" + id), organizador, evento("Alterado", ceilandia.getId()))
                .andExpect(status().isForbidden());
        enviar(post("/api/v1/eventos"), organizador, evento("Novo", ceilandia.getId()))
                .andExpect(status().isForbidden());

        // removendo da equipe, perde o acesso
        mvc.perform(delete("/api/v1/eventos/" + id + "/equipe/" + org).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isNoContent());
        obter("/api/v1/eventos/" + id, organizador).andExpect(status().isForbidden());
    }

    @Test
    void palestranteDeSessaoDeOutroEventoERejeitado() throws Exception {
        Long a = novoEvento(gestor, "Evento A");
        Long b = novoEvento(gestor, "Evento B");
        LocalDateTime d = LocalDateTime.now().plusDays(5);
        Long sessaoB = id(enviar(post("/api/v1/eventos/" + b + "/sessoes"), gestor,
                sessao("Painel", d, d.plusHours(1), null)));
        enviar(post("/api/v1/eventos/" + a + "/equipe"), gestor, equipe(advogado(gestor), "PALESTRANTE", sessaoB))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("SESSAO_INVALIDA")));
        // mesma pessoa pode palestrar em duas sessoes diferentes
        Long p = advogado(gestor);
        Long s1 = id(enviar(post("/api/v1/eventos/" + b + "/sessoes"), gestor, sessao("S1", d, d.plusHours(1), null)));
        enviar(post("/api/v1/eventos/" + b + "/equipe"), gestor, equipe(p, "PALESTRANTE", sessaoB))
                .andExpect(status().isCreated());
        enviar(post("/api/v1/eventos/" + b + "/equipe"), gestor, equipe(p, "PALESTRANTE", s1))
                .andExpect(status().isCreated());
    }

    @Test
    void statusDuplicarEExcluir() throws Exception {
        Long id = novoEvento(gestor, "Workshop");
        LocalDateTime d = LocalDateTime.now().plusDays(20);
        enviar(post("/api/v1/eventos/" + id + "/sessoes"), gestor, sessao("Parte 1", d, d.plusHours(4), null));
        enviar(post("/api/v1/eventos/" + id + "/equipe"), gestor, equipe(advogado(gestor), "PALESTRANTE", null));

        acao(id, "encerrar-inscricoes").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("TRANSICAO_INVALIDA")));
        acao(id, "publicar").andExpect(status().isOk()).andExpect(jsonPath("$.status", is("PUBLICADO")));
        mvc.perform(delete("/api/v1/eventos/" + id).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isUnprocessableEntity());

        String copia = enviar(post("/api/v1/eventos/" + id + "/duplicar"), gestor, "")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("RASCUNHO")))
                .andExpect(jsonPath("$.titulo", is("Cópia de Workshop")))
                .andExpect(jsonPath("$.totalSessoes", is(1)))
                .andExpect(jsonPath("$.totalEquipe", is(1)))
                .andReturn().getResponse().getContentAsString();
        Long copiaId = ((Number) JsonPath.read(copia, "$.id")).longValue();
        mvc.perform(delete("/api/v1/eventos/" + copiaId).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isNoContent());

        enviar(post("/api/v1/eventos/" + id + "/cancelar"), gestor, "{\"motivo\":\"\"}")
                .andExpect(status().isBadRequest());
        enviar(post("/api/v1/eventos/" + id + "/cancelar"), gestor, "{\"motivo\":\"Palestrante indisponível\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status", is("CANCELADO")));
        enviar(post("/api/v1/eventos/" + id + "/sessoes"), gestor, sessao("Nova", d, d.plusHours(1), null))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void bannerPublicoEValidacaoDoTipo() throws Exception {
        Long id = novoEvento(gestor, "Com banner");
        String json = mvc.perform(multipart("/api/v1/eventos/" + id + "/banner")
                .file(new MockMultipartFile("arquivo", "banner.png", "image/png", PNG))
                .header("Authorization", "Bearer " + gestor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bannerUrl", not(nullValue())))
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(json, "$.bannerUrl");
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(PNG));

        // extensao de imagem com conteudo de texto e recusada
        mvc.perform(multipart("/api/v1/eventos/" + id + "/banner")
                .file(new MockMultipartFile("arquivo", "falso.png", "image/png", "<script>".getBytes()))
                .header("Authorization", "Bearer " + gestor))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("TIPO_ARQUIVO_INVALIDO")));
        mvc.perform(multipart("/api/v1/eventos/" + id + "/banner")
                .file(new MockMultipartFile("arquivo", "banner.png", "image/png", PNG))
                .header("Authorization", "Bearer " + gestorOutra))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------

    private ResultActions acao(Long id, String acao) throws Exception {
        return enviar(post("/api/v1/eventos/" + id + "/" + acao), gestor, "");
    }

    private Long novoEvento(String token, String titulo) throws Exception {
        return id(enviar(post("/api/v1/eventos"), token, evento(titulo, ceilandia.getId()))
                .andExpect(status().isCreated()));
    }

    private static String evento(String titulo, Long unidadeId) {
        LocalDateTime inicio = LocalDateTime.now().plusDays(30).withNano(0);
        return """
                {"unidadeId":%d,"comissaoId":null,"titulo":"%s","slug":null,"descricao":null,"tipo":"CURSO",
                 "modalidade":"PRESENCIAL","local":"Auditório","endereco":null,"linkTransmissao":null,
                 "dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,"cargaHorariaTotal":null,
                 "capacidade":100,"permiteListaEspera":true,"inscricoesAbertura":null,"inscricoesEncerramento":null,
                 "gratuito":true,"valorBase":null,"instrucoesPagamento":null,"horasLimiteCancelamento":24,
                 "frequenciaMinimaCertificado":75,"publico":true}"""
                .formatted(unidadeId, titulo, inicio, inicio.plusDays(2));
    }

    private static String sessao(String titulo, LocalDateTime inicio, LocalDateTime fim, Integer carga) {
        return "{\"titulo\":\"%s\",\"inicio\":\"%s\",\"fim\":\"%s\",\"cargaHoraria\":%s}".formatted(titulo,
                inicio.withNano(0), fim.withNano(0), carga);
    }

    private static String equipe(Long pessoaId, String funcao, Long sessaoId) {
        return "{\"pessoaId\":%d,\"funcao\":\"%s\",\"sessaoId\":%s,\"miniCurriculo\":\"Advogada.\"}".formatted(pessoaId,
                funcao, sessaoId);
    }

    private Long advogado(String token) throws Exception {
        String oab = String.valueOf(SEQ.incrementAndGet());
        return id(enviar(post("/api/v1/pessoas"), token, "{\"nomeCompleto\":\"Palestrante " + oab
                + "\",\"oabNumero\":\"" + oab + "\",\"tipo\":\"ADVOGADO\"}").andExpect(status().isCreated()));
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
