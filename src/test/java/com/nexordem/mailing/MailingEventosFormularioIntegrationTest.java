package com.nexordem.mailing;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.service.FilaEmailService;

import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

/** Fase 8: divulgar evento, modelos de evento no editor visual e formulario publico de inscricao na lista. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MailingEventosFormularioIntegrationTest {

    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    private static final String SENHA = "Senha#Fase8x1";
    private static final String GESTOR = "gestor.fase8@teste.local";
    private static final String API = "/api/v1/mailing";
    private static final String PUB = "/api/v1/publico/mailing/inscricao/";
    private static final Pattern LINK = Pattern.compile("/m/confirmar-inscricao/([\\w-]+)");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private FilaEmailService fila;

    private Unidade ceilandia;
    private String gestor;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        if (!usuarioRepository.existsByEmailIgnoreCase(GESTOR)) {
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome("Gestor Fase 8");
            u.setEmail(GESTOR);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(ceilandia));
            usuarioRepository.save(u);
        }
        gestor = login(GESTOR, SENHA);
    }

    @Test
    void divulgarEventoCriaCampanhaComConvitePreenchido() throws Exception {
        String s = sufixo();
        Long evento = id(enviar(post("/api/v1/eventos"), evento("Palestra " + s, "palestra-" + s))
                .andExpect(status().isCreated()));

        // rascunho nao pode ser divulgado
        enviar(post(API + "/campanhas/de-evento/" + evento), "").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("EVENTO_NAO_DIVULGAVEL")));

        enviar(post("/api/v1/eventos/" + evento + "/publicar"), "").andExpect(status().isOk());
        Long campanha = id(enviar(post(API + "/campanhas/de-evento/" + evento), "").andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome", is("Divulgação: Palestra " + s)))
                .andExpect(jsonPath("$.status", is("RASCUNHO"))));

        String html = obter(API + "/campanhas/" + campanha).andExpect(status().isOk())
                .andExpect(jsonPath("$.assunto", is("Convite: Palestra " + s))).andReturn().getResponse()
                .getContentAsString();
        String corpo = JsonPath.read(html, "$.html");
        assertThat(corpo).contains("Palestra " + s).contains("Auditório da OAB").contains("/agenda/palestra-" + s)
                .doesNotContain("Nome do evento ou da palestra").doesNotContain("href=\"https://\"")
                .contains("{{link.descadastro}}");
        String mjml = JsonPath.read(html, "$.mjml");
        assertThat(mjml).contains("Palestra " + s).doesNotContain("Nome do evento ou da palestra");
    }

    @Test
    void modeloDeEventoNoEditorVisualEDesfazer() throws Exception {
        String s = sufixo();
        Long modelo = id(enviar(post("/api/v1/modelos-email"), """
                {"unidadeId":%d,"nome":"Lembrete visual %s","finalidade":"PERSONALIZADO","assunto":"Lembrete",
                 "corpoHtml":"<p>Texto simples {{participante.nome}}</p>","ativo":true}"""
                .formatted(ceilandia.getId(), s)).andExpect(status().isCreated()));
        obter("/api/v1/modelos-email/" + modelo + "/visual").andExpect(status().isOk())
                .andExpect(jsonPath("$.html", is("")));

        String doc = "<!doctype html><html><head><style>.x{color:red}</style></head><body>"
                + "<h1>Olá, {{participante.primeiroNome}}</h1><p>{{evento.titulo}}</p>"
                + "<div class=\\\"nx-rodape\\\"><p>Sair: <a href=\\\"{{link.descadastro}}\\\">descadastrar</a></p></div>"
                + "<script>alert(1)</script></body></html>";
        enviar(put("/api/v1/modelos-email/" + modelo + "/visual"),
                "{\"conteudoJson\":{\"blocos\":[1]},\"html\":\"" + doc + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.visual", is(true)))
                .andExpect(jsonPath("$.corpoHtml", not(containsString("<script"))));
        obter("/api/v1/modelos-email/" + modelo + "/visual").andExpect(jsonPath("$.conteudoJson.blocos[0]", is(1)));

        // previa do visual: documento proprio, variaveis trocadas e rodape de campanha virando aviso transacional
        String previa = enviar(post("/api/v1/modelos-email/pre-visualizar"), """
                {"assunto":"Lembrete","corpoHtml":"%s","unidadeId":%d,"visual":true}"""
                .formatted(doc, ceilandia.getId())).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        String h = JsonPath.read(previa, "$.html");
        assertThat(h).doesNotContain("{{participante.primeiroNome}}").doesNotContain("link.descadastro")
                .contains("por causa da sua inscrição em um evento").doesNotContain("<script");

        // editar o texto simples de um modelo visual nao apaga o html do editor
        enviar(put("/api/v1/modelos-email/" + modelo), """
                {"unidadeId":%d,"nome":"Lembrete visual %s","finalidade":"PERSONALIZADO","assunto":"Lembrete 2",
                 "corpoHtml":"x","ativo":true}""".formatted(ceilandia.getId(), s)).andExpect(status().isOk())
                .andExpect(jsonPath("$.assunto", is("Lembrete 2")))
                .andExpect(jsonPath("$.corpoHtml", containsString("nx-rodape")));

        mvc.perform(delete("/api/v1/modelos-email/" + modelo + "/visual").header("Authorization", "Bearer " + gestor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.visual", is(false)))
                .andExpect(jsonPath("$.corpoHtml", is("<p>Texto simples {{participante.nome}}</p>")));
    }

    @Test
    void formularioPublicoComDuplaConfirmacao() throws Exception {
        String s = sufixo();
        Long padrao = categoria("Formulário " + s);
        Long outra = categoria("Cursos " + s);
        Long u = ceilandia.getId();

        // desligado: 404 publico
        enviar(put(API + "/formulario?unidadeId=" + u), """
                {"ativo":false,"titulo":"Novidades","texto":null,"categoriaPadraoId":null,"permitirEscolher":false}""")
                .andExpect(status().isOk());
        mvc.perform(get(PUB + u)).andExpect(status().isNotFound());

        enviar(put(API + "/formulario?unidadeId=" + u), """
                {"ativo":true,"titulo":"Novidades da subseção","texto":"Convites e cursos.","categoriaPadraoId":%d,
                 "permitirEscolher":true}""".formatted(padrao)).andExpect(status().isOk())
                .andExpect(jsonPath("$.link", containsString("/m/inscricao/" + u)));
        mvc.perform(get(PUB + u)).andExpect(status().isOk()).andExpect(jsonPath("$.titulo", is("Novidades da subseção")))
                .andExpect(jsonPath("$.unidadeNome", is("Ceilândia")))
                .andExpect(jsonPath("$.categorias[?(@.id == " + outra + ")]", hasSize(1)));

        // sem consentimento
        publico(post(PUB + u), "{\"nome\":\"Rita\",\"email\":\"rita." + s + "@x.com\",\"consentimento\":false}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("CONSENTIMENTO_NECESSARIO")));

        String email = "rita." + s + "@x.com";
        String pedido = "{\"nome\":\"Rita Lima\",\"email\":\"" + email.toUpperCase() + "\",\"categoriaId\":" + outra
                + ",\"consentimento\":true}";
        smtp.reset();
        publico(post(PUB + u), pedido).andExpect(status().isAccepted());
        publico(post(PUB + u), pedido).andExpect(status().isAccepted()); // repetido: nao manda outro link
        fila.processarFila();
        MimeMessage[] recebidos = Arrays.stream(smtp.getReceivedMessages()).filter(m -> para(m, email))
                .toArray(MimeMessage[]::new);
        assertThat(recebidos).hasSize(1);
        Matcher m = LINK.matcher(GreenMailUtil.getBody(recebidos[0]).replace("=\r\n", ""));
        assertThat(m.find()).isTrue();
        String token = m.group(1);

        // antes de confirmar nao existe contato
        obter(API + "/contatos?unidadeId=" + u + "&termo=" + email).andExpect(jsonPath("$.page.totalElements", is(0)));

        mvc.perform(post(PUB + "confirmar/" + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unidadeNome", is("Ceilândia")))
                .andExpect(jsonPath("$.categoriaNome", is("Cursos " + s)))
                .andExpect(jsonPath("$.emailMascarado", not(containsString("rita."))));
        mvc.perform(post(PUB + "confirmar/" + token)).andExpect(status().isOk()); // idempotente
        obter(API + "/contatos?unidadeId=" + u + "&termo=" + email).andExpect(jsonPath("$.page.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].origem", is("FORMULARIO")))
                .andExpect(jsonPath("$.content[0].baseLegalLgpd", is("CONSENTIMENTO")))
                .andExpect(jsonPath("$.content[0].status", is("ATIVO")));
        mvc.perform(post(PUB + "confirmar/nao-existe")).andExpect(status().isNotFound());

        // categoria de outra unidade nao pode ser padrao
        Long brazlandia = unidadeRepository.findAll().stream().filter(x -> !x.getId().equals(u)).findFirst()
                .orElseThrow().getId();
        enviar(put(API + "/formulario?unidadeId=" + brazlandia), """
                {"ativo":true,"titulo":"X","categoriaPadraoId":%d,"permitirEscolher":false}""".formatted(padrao))
                .andExpect(status().isForbidden());
    }

    private static boolean para(MimeMessage m, String email) {
        try {
            return ((InternetAddress) m.getAllRecipients()[0]).getAddress().equals(email);
        } catch (Exception e) {
            return false;
        }
    }

    private String evento(String titulo, String slug) {
        LocalDateTime inicio = LocalDateTime.now().plusDays(30).withHour(14).withMinute(0).withSecond(0).withNano(0);
        return """
                {"unidadeId":%d,"comissaoId":null,"titulo":"%s","slug":"%s","descricao":"<p>Tema atual.</p>",
                 "tipo":"PALESTRA","modalidade":"PRESENCIAL","local":"Auditório da OAB","endereco":"Rua 1",
                 "linkTransmissao":null,"dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,
                 "cargaHorariaTotal":null,"capacidade":100,"permiteListaEspera":true,"inscricoesAbertura":null,
                 "inscricoesEncerramento":null,"gratuito":true,"valorBase":null,"instrucoesPagamento":null,
                 "horasLimiteCancelamento":24,"frequenciaMinimaCertificado":75,"publico":true}"""
                .formatted(ceilandia.getId(), titulo, slug, inicio, inicio.plusHours(2));
    }

    private Long categoria(String nome) throws Exception {
        return id(enviar(post(API + "/categorias"), "{\"unidadeId\":%d,\"nome\":\"%s\"}".formatted(ceilandia.getId(),
                nome)).andExpect(status().isCreated()));
    }

    private static Long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private static String sufixo() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private String login(String email, String senha) throws Exception {
        String r = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(r, "$.accessToken");
    }

    private ResultActions publico(MockHttpServletRequestBuilder req, String json) throws Exception {
        return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder req, String json) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + gestor).contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions obter(String url) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + gestor));
    }
}
