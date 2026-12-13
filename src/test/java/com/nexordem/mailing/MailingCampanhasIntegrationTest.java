package com.nexordem.mailing;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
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

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.mailing.enumerator.StatusEnvioCampanha;
import com.nexordem.mailing.repository.CampanhaEnvioRepository;
import com.nexordem.mailing.repository.CampanhaMailingRepository;
import com.nexordem.mailing.service.DisparoCampanhaService;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.service.FilaEmailService;

import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MailingCampanhasIntegrationTest {

    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    private static final String SENHA = "Senha#Campanha1";
    private static final String GESTOR = "gestor.campanhas@teste.local";
    private static final String API = "/api/v1/mailing";
    private static final String HTML = "<html><body><p>Olá, {{contato.primeiroNome | \\\"colega\\\"}}!</p>"
            + "<a href=\\\"{{link.descadastro}}\\\">Descadastrar</a></body></html>";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private DisparoCampanhaService disparo;
    @Autowired
    private FilaEmailService fila;
    @Autowired
    private CampanhaMailingRepository campanhas;
    @Autowired
    private CampanhaEnvioRepository envios;

    private Unidade ceilandia;
    private Unidade sede;
    private String gestor;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        sede = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("OAB/DF - Sede")).findFirst()
                .orElseThrow();
        if (!usuarioRepository.existsByEmailIgnoreCase(GESTOR)) {
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome("Gestor Campanhas");
            u.setEmail(GESTOR);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(ceilandia));
            usuarioRepository.save(u);
        }
        gestor = token();
        limite(1000);
    }

    @Test
    void enviarAgoraEmLotesComLimiteEDescadastroDepoisDoDisparo() throws Exception {
        String s = sufixo();
        Long u = ceilandia.getId();
        Long prev = categoria("Previdência " + s);
        Long trab = categoria("Trabalho " + s);
        contato(prev, "Ana Souza", "ana." + s + "@x.com");
        contato(prev, "Bruno Reis", "bruno." + s + "@x.com");
        Long carla = contato(trab, "Carla Dias", "carla." + s + "@x.com");
        Long davi = contato(trab, "Davi", "davi." + s + "@x.com");
        contato(trab, "Edu", "edu." + s + "@x.com");
        enviar(patch(API + "/contatos/" + davi + "/status"), "{\"status\":\"DESCADASTRADO\"}")
                .andExpect(status().isOk());
        enviar(post(API + "/supressao"),
                "{\"unidadeId\":%d,\"email\":\"edu.%s@x.com\",\"motivo\":\"DESCADASTRO\"}".formatted(u, s))
                .andExpect(status().isCreated());

        String destinos = "\"tipoDestinatario\":\"CATEGORIAS\",\"categoriaIds\":[%d,%d]".formatted(prev, trab);
        enviar(post(API + "/campanhas/destinatarios/contagem"), "{\"unidadeId\":%d,%s}".formatted(u, destinos))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total", is(3)))
                .andExpect(jsonPath("$.selecionados", is(5))).andExpect(jsonPath("$.descadastrados", is(2)));

        Long id = criar("Boletim " + s, destinos);
        // sem conteudo nao envia
        obter(API + "/campanhas/" + id + "/verificacao").andExpect(jsonPath("$.podeEnviar", is(false)))
                .andExpect(jsonPath("$.itens[*].codigo", hasItem("SEM_CONTEUDO")));
        enviar(post(API + "/campanhas/" + id + "/enviar"), "").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("CAMPANHA_NAO_PRONTA")));
        // conteudo sem link de descadastro tambem nao
        enviar(put(API + "/campanhas/" + id + "/conteudo"), "{\"html\":\"<p>Oi</p>\"}").andExpect(status().isOk());
        enviar(post(API + "/campanhas/" + id + "/enviar"), "").andExpect(status().isUnprocessableEntity());
        enviar(put(API + "/campanhas/" + id + "/conteudo"), "{\"conteudoJson\":{\"pages\":[]},\"html\":\"" + HTML + "\"}")
                .andExpect(status().isOk());

        enviar(post(API + "/campanhas/" + id + "/enviar"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ENVIANDO"))).andExpect(jsonPath("$.totalDestinatarios", is(3)))
                .andExpect(jsonPath("$.totalIgnorados", is(2)));
        // depois do disparo nao muda mais
        enviar(put(API + "/campanhas/" + id + "/conteudo"), "{\"html\":\"" + HTML + "\"}")
                .andExpect(status().isUnprocessableEntity());

        // limite: so 2 por minuto
        fila.processarFila();
        limite(1000 - disparo.vagas(u) + 2);
        smtp.reset();
        disparo.ciclo();
        fila.processarFila();
        disparo.depoisDaFila();
        obter(API + "/campanhas/" + id).andExpect(jsonPath("$.status", is("ENVIANDO")))
                .andExpect(jsonPath("$.totalEnviados", is(2))).andExpect(jsonPath("$.pendentes", is(1)));
        assertThat(disparo.vagas(u)).isZero();

        // Carla sai da lista antes de chegar a vez dela
        enviar(patch(API + "/contatos/" + carla + "/status"), "{\"status\":\"DESCADASTRADO\"}")
                .andExpect(status().isOk());
        limite(1000);
        disparo.ciclo();
        fila.processarFila();
        disparo.depoisDaFila();
        obter(API + "/campanhas/" + id).andExpect(jsonPath("$.status", is("CONCLUIDA")))
                .andExpect(jsonPath("$.totalEnviados", is(2))).andExpect(jsonPath("$.totalIgnorados", is(3)));
        obter(API + "/campanhas/" + id + "/destinatarios?status=IGNORADO_SUPRESSAO")
                .andExpect(jsonPath("$.page.totalElements", is(3)))
                .andExpect(jsonPath("$.content[*].erro", hasItem("Saiu da lista depois do disparo")));

        List<MimeMessage> recebidos = Arrays.stream(smtp.getReceivedMessages())
                .filter(m -> GreenMailUtil.getBody(m).contains(s) || destinatario(m).contains(s)).toList();
        assertThat(recebidos).hasSize(2);
        assertThat(recebidos).extracting(MailingCampanhasIntegrationTest::destinatario)
                .containsExactlyInAnyOrder("ana." + s + "@x.com", "bruno." + s + "@x.com");
        MimeMessage ana = recebidos.stream().filter(m -> destinatario(m).startsWith("ana.")).findFirst().orElseThrow();
        assertThat(ana.getSubject()).isEqualTo("Novidades para Ana");
        assertThat(((InternetAddress) ana.getFrom()[0]).getPersonal()).isEqualTo("Subseção Teste");
        assertThat(((InternetAddress) ana.getReplyTo()[0]).getAddress()).isEqualTo("contato@ceilandia.teste");
        String corpo = GreenMailUtil.getBody(ana);
        assertThat(corpo).contains("Ana").doesNotContain("{{");
        String token = envios.findAll().stream().filter(e -> e.getEmail().equals("ana." + s + "@x.com")).findFirst()
                .orElseThrow().getTokenRastreio();
        assertThat(corpo).contains("/m/descadastro/" + token);
    }

    @Test
    void pausarRetomarECancelar() throws Exception {
        String s = sufixo();
        Long cat = categoria("Pausa " + s);
        for (int i = 0; i < 3; i++) {
            contato(cat, "P" + i, "p" + i + "." + s + "@x.com");
        }
        Long id = criar("Pausa " + s, "\"tipoDestinatario\":\"CATEGORIAS\",\"categoriaIds\":[%d]".formatted(cat));
        enviar(put(API + "/campanhas/" + id + "/conteudo"), "{\"html\":\"" + HTML + "\"}").andExpect(status().isOk());
        enviar(post(API + "/campanhas/" + id + "/pausar"), "").andExpect(status().isUnprocessableEntity());
        enviar(post(API + "/campanhas/" + id + "/enviar"), "").andExpect(status().isOk());

        disparo.ciclo();
        assertThat(naFila(id)).isEqualTo(3);
        enviar(post(API + "/campanhas/" + id + "/pausar"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PAUSADA")));
        assertThat(naFila(id)).isZero();
        disparo.ciclo();
        assertThat(naFila(id)).isZero();

        enviar(post(API + "/campanhas/" + id + "/retomar"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ENVIANDO")));
        disparo.ciclo();
        assertThat(naFila(id)).isEqualTo(3);

        enviar(post(API + "/campanhas/" + id + "/cancelar"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CANCELADA")));
        assertThat(envios.findAll().stream().filter(e -> e.getCampanhaId().equals(id)))
                .allMatch(e -> e.getStatus() == StatusEnvioCampanha.CANCELADO);
        fila.processarFila();
        disparo.depoisDaFila();
        obter(API + "/campanhas/" + id).andExpect(jsonPath("$.status", is("CANCELADA")))
                .andExpect(jsonPath("$.totalEnviados", is(0)));
        // duplicar volta como rascunho
        enviar(post(API + "/campanhas/" + id + "/duplicar"), "").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("RASCUNHO"))).andExpect(jsonPath("$.nome", is("Cópia de Pausa " + s)));
    }

    @Test
    void agendarNaoDisparaDuasVezesEOutraUnidadeNaoVe() throws Exception {
        String s = sufixo();
        Long cat = categoria("Agenda " + s);
        contato(cat, "Agenda", "agenda." + s + "@x.com");
        contato(cat, "Agenda Dois", "agenda2." + s + "@x.com");
        Long id = criar("Agenda " + s, "\"tipoDestinatario\":\"CATEGORIAS\",\"categoriaIds\":[%d]".formatted(cat));
        enviar(put(API + "/campanhas/" + id + "/conteudo"), "{\"html\":\"" + HTML + "\"}").andExpect(status().isOk());

        enviar(post(API + "/campanhas/" + id + "/agendar"), "{\"agendadaPara\":\"2020-01-01T10:00:00\"}")
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("AGENDAMENTO_PASSADO")));
        String futuro = LocalDateTime.now().plusDays(1).withNano(0).toString();
        enviar(post(API + "/campanhas/" + id + "/agendar"), "{\"agendadaPara\":\"" + futuro + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status", is("AGENDADA")));
        // ainda nao chegou a hora
        disparo.iniciarAgendadas();
        obter(API + "/campanhas/" + id).andExpect(jsonPath("$.status", is("AGENDADA")));
        // agendada ainda pode ser editada
        enviar(put(API + "/campanhas/" + id), corpo("Agenda editada " + s,
                "\"tipoDestinatario\":\"CATEGORIAS\",\"categoriaIds\":[%d]".formatted(cat))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("AGENDADA")));

        // chega a hora: dois processos tentam ao mesmo tempo
        var c = campanhas.findById(id).orElseThrow();
        c.setAgendadaPara(LocalDateTime.now().minusMinutes(1));
        campanhas.saveAndFlush(c);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Callable<Integer>> tarefas = List.of(disparo::iniciarAgendadas, disparo::iniciarAgendadas);
        List<Integer> iniciadas = new ArrayList<>();
        for (Future<Integer> f : pool.invokeAll(tarefas)) {
            iniciadas.add(f.get());
        }
        pool.shutdown();
        assertThat(iniciadas.stream().mapToInt(Integer::intValue).sum()).isGreaterThanOrEqualTo(1);
        assertThat(envios.findAll().stream().filter(e -> e.getCampanhaId().equals(id))).hasSize(2);
        obter(API + "/campanhas/" + id).andExpect(jsonPath("$.status", is("ENVIANDO")))
                .andExpect(jsonPath("$.totalDestinatarios", is(2)));

        // outra unidade
        String admin = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"admin@teste.local\",\"senha\":\"SenhaAdminTeste#1\"}")).andReturn().getResponse()
                .getContentAsString();
        String tokenAdmin = JsonPath.read(admin, "$.accessToken");
        String daSede = mvc.perform(post(API + "/campanhas").header("Authorization", "Bearer " + tokenAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"unidadeId\":%d,\"nome\":\"Sede %s\",\"tipoDestinatario\":\"CATEGORIAS\"}"
                        .formatted(sede.getId(), s)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer idSede = JsonPath.read(daSede, "$.id");
        obter(API + "/campanhas/" + idSede).andExpect(status().isForbidden());
        obter(API + "/campanhas?unidadeId=" + sede.getId()).andExpect(status().isForbidden());
    }

    @Test
    void usarTemplateDeFabricaCriaRascunhoComConteudo() throws Exception {
        String lista = obter(API + "/templates?unidadeId=" + ceilandia.getId()).andReturn().getResponse()
                .getContentAsString();
        List<Integer> ids = JsonPath.read(lista, "$[?(@.nome == 'Newsletter')].id");
        enviar(post(API + "/campanhas/de-template/" + ids.get(0) + "?unidadeId=" + ceilandia.getId()), "")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status", is("RASCUNHO")))
                .andExpect(jsonPath("$.templateOrigemId", is(ids.get(0))))
                .andExpect(jsonPath("$.remetenteNome", is("Ceilândia")))
                .andExpect(jsonPath("$.mjml", org.hamcrest.Matchers.containsString("<mjml")))
                .andExpect(jsonPath("$.html", org.hamcrest.Matchers.containsString("link.descadastro")));
    }

    // ------------------------------------------------------------------ apoio

    private long naFila(Long campanhaId) {
        return envios.findAll().stream().filter(e -> e.getCampanhaId().equals(campanhaId)
                && e.getStatus() == StatusEnvioCampanha.PENDENTE && e.getEmailMensagemId() != null).count();
    }

    private void limite(int porMinuto) throws Exception {
        enviar(put(API + "/configuracao?unidadeId=" + ceilandia.getId()),
                "{\"limitePorMinuto\":%d,\"limitePorHora\":50000}".formatted(porMinuto)).andExpect(status().isOk());
    }

    private Long criar(String nome, String destinos) throws Exception {
        String r = enviar(post(API + "/campanhas"), corpo(nome, destinos)).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    private String corpo(String nome, String destinos) {
        return """
                {"unidadeId":%d,"nome":"%s","assunto":"Novidades para {{contato.primeiroNome}}",
                 "remetenteNome":"Subseção Teste","responderPara":"contato@ceilandia.teste",%s}"""
                .formatted(ceilandia.getId(), nome, destinos);
    }

    private Long categoria(String nome) throws Exception {
        String r = enviar(post(API + "/categorias"), "{\"unidadeId\":%d,\"nome\":\"%s\"}".formatted(ceilandia.getId(),
                nome)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    private Long contato(Long categoria, String nome, String email) throws Exception {
        String r = enviar(post(API + "/contatos"), """
                {"unidadeId":%d,"categoriaId":%d,"nome":"%s","email":"%s","baseLegalLgpd":"LEGITIMO_INTERESSE"}"""
                .formatted(ceilandia.getId(), categoria, nome, email)).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    private static String destinatario(MimeMessage m) {
        try {
            return ((InternetAddress) m.getAllRecipients()[0]).getAddress();
        } catch (Exception e) {
            return "";
        }
    }

    private static String sufixo() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private String token() throws Exception {
        String r = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + GESTOR + "\",\"senha\":\"" + SENHA + "\"}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(r, "$.accessToken");
    }

    private ResultActions enviar(MockHttpServletRequestBuilder req, String json) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + gestor).contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions obter(String url) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + gestor));
    }
}
