package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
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

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.EmailMensagem;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.StatusEmail;
import com.nexordem.repository.EmailMensagemRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.service.EmailsAutomaticosService;
import com.nexordem.service.FilaEmailService;

import jakarta.mail.internet.MimeMessage;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "api.arquivos.diretorio=target/arquivos-teste" })
class EmailEventoIntegrationTest {

    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR = "gestor.email@teste.local";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private EmailMensagemRepository mensagens;
    @Autowired
    private FilaEmailService fila;
    @Autowired
    private com.nexordem.repository.InscricaoEventoRepository inscricoes;
    @Autowired
    private EmailsAutomaticosService automaticos;

    private Unidade ceilandia;
    private String gestor;
    private String admin;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        if (!usuarioRepository.existsByEmailIgnoreCase(GESTOR)) {
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome("Gestor e-mail");
            u.setEmail(GESTOR);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(ceilandia));
            usuarioRepository.save(u);
        }
        gestor = token(GESTOR, SENHA);
        admin = token("admin@teste.local", "SenhaAdminTeste#1");
    }

    @Test
    void eventoGratuitoMandaConfirmacaoComQrCode() throws Exception {
        Evento ev = evento(null, 30);
        String cpf = InscricaoEventoIntegrationTest.cpf();
        String codigo = inscrever(ev.slug(), cpf);
        EmailMensagem m = unica(codigo, FinalidadeEmail.CONFIRMACAO_INSCRICAO);
        assertThat(m.getAnexos()).contains("QRCODE");
        assertThat(m.getCorpoHtml()).contains("cid:qrcode").contains(codigo);

        fila.processarFila();
        MimeMessage recebida = recebidaPor(cpf + "@teste.local");
        assertThat(recebida.getSubject()).isEqualTo("Inscrição confirmada: " + ev.titulo());
        assertThat(GreenMailUtil.getWholeMessage(recebida)).contains("Content-ID: <qrcode>");
        assertThat(mensagens.findById(m.getId()).orElseThrow().getStatus()).isEqualTo(StatusEmail.ENVIADO);

        // historico do evento
        obter("/api/v1/eventos/" + ev.id() + "/emails", gestor).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status", is("ENVIADO")));
    }

    @Test
    void eventoPagoRecebidaDepoisPagamentoConfirmadoDepoisCancelamento() throws Exception {
        Evento ev = evento("90.00", 30);
        String cpf = InscricaoEventoIntegrationTest.cpf();
        String codigo = inscrever(ev.slug(), cpf);
        EmailMensagem recebida = unica(codigo, FinalidadeEmail.INSCRICAO_RECEBIDA);
        assertThat(recebida.getCorpoHtml()).contains("Valor a pagar").contains("PIX: chave@teste");

        Long id = idInscricao(ev.id(), codigo);
        mvc.perform(multipart("/api/v1/eventos/" + ev.id() + "/inscricoes/" + id + "/pagamentos")
                .file(new MockMultipartFile("dados", "", "application/json",
                        "{\"valor\":90.00,\"forma\":\"PIX\"}".getBytes()))
                .header("Authorization", "Bearer " + gestor)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CONFIRMADA")));
        unica(codigo, FinalidadeEmail.PAGAMENTO_CONFIRMADO);

        enviar(post("/api/v1/eventos/" + ev.id() + "/inscricoes/" + id + "/cancelar"), gestor,
                "{\"motivo\":\"Pedido do participante\"}").andExpect(status().isOk());
        assertThat(unica(codigo, FinalidadeEmail.CANCELAMENTO).getCorpoHtml()).contains("Pedido do participante");
    }

    @Test
    void configuracaoDoEventoDesligaAutomaticos() throws Exception {
        Evento ev = evento(null, 30);
        enviar(put("/api/v1/eventos/" + ev.id() + "/emails-automaticos"), gestor,
                "{\"inscricaoRecebida\":true,\"confirmacao\":false,\"pagamentoConfirmado\":true,\"vagaLiberada\":true,"
                        + "\"cancelamento\":true,\"lembrete\":false,\"lembreteDiasAntes\":3}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.lembreteDiasAntes", is(3)));
        String codigo = inscrever(ev.slug(), InscricaoEventoIntegrationTest.cpf());
        assertThat(daInscricao(codigo)).isEmpty();
    }

    @Test
    void modeloDaUnidadeValeMaisQueODoSistemaEPrevia() throws Exception {
        Number modeloId = JsonPath.read(enviar(post("/api/v1/modelos-email"), gestor, """
                {"unidadeId":%d,"nome":"Confirmação Ceilândia","finalidade":"CONFIRMACAO_INSCRICAO",
                 "assunto":"Ceilândia confirma: {{evento.titulo}}","corpoHtml":"<p>Oi {{participante.primeiroNome}}</p>"}"""
                .formatted(ceilandia.getId())).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(), "$.id");
        try {
            confirmacaoDaUnidade();
        } finally {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .delete("/api/v1/modelos-email/" + modeloId).header("Authorization", "Bearer " + gestor))
                    .andExpect(status().isNoContent());
        }
    }

    private void confirmacaoDaUnidade() throws Exception {
        // gestor nao mexe nos modelos do sistema todo
        enviar(post("/api/v1/modelos-email"), gestor, """
                {"nome":"Global","finalidade":"LEMBRETE","assunto":"x","corpoHtml":"<p>x</p>"}""")
                .andExpect(status().isForbidden());

        Evento ev = evento(null, 30);
        String codigo = inscrever(ev.slug(), InscricaoEventoIntegrationTest.cpf());
        assertThat(unica(codigo, FinalidadeEmail.CONFIRMACAO_INSCRICAO).getAssunto())
                .isEqualTo("Ceilândia confirma: " + ev.titulo());

        enviar(post("/api/v1/modelos-email/pre-visualizar"), gestor,
                "{\"assunto\":\"{{inscricao.codigo}}\",\"corpoHtml\":\"<p>{{inscricao.qrcode}}</p>\",\"codigoInscricao\":\""
                        + codigo + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.assunto", is(codigo)))
                .andExpect(jsonPath("$.html", containsString("data:image/png;base64,")));
        enviar(post("/api/v1/modelos-email/pre-visualizar"), admin,
                "{\"assunto\":\"Olá {{participante.primeiroNome}}\",\"corpoHtml\":\"<p>x</p>\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.assunto", is("Olá Maria")));
    }

    @Test
    void lembreteSaiUmaVezSo() throws Exception {
        Evento ev = evento(null, 1);
        String codigo = inscrever(ev.slug(), InscricaoEventoIntegrationTest.cpf());
        assertThat(automaticos.enfileirarLembretes()).isGreaterThanOrEqualTo(1);
        automaticos.enfileirarLembretes();
        assertThat(daInscricao(codigo).stream().filter(m -> m.getFinalidade() == FinalidadeEmail.LEMBRETE))
                .hasSize(1);
    }

    @Test
    void falhaDeEnvioTentaDeNovoEDepoisPodeSerReenviada() throws Exception {
        Evento ev = evento(null, 30);
        String codigo = inscrever(ev.slug(), InscricaoEventoIntegrationTest.cpf());
        EmailMensagem m = unica(codigo, FinalidadeEmail.CONFIRMACAO_INSCRICAO);
        m.setDestinatario("endereco invalido@@");
        mensagens.save(m);
        fila.processarFila();
        EmailMensagem depois = mensagens.findById(m.getId()).orElseThrow();
        assertThat(depois.getStatus()).isEqualTo(StatusEmail.PENDENTE);
        assertThat(depois.getTentativas()).isEqualTo(1);
        assertThat(depois.getProximaTentativaEm()).isAfter(LocalDateTime.now());

        depois.setStatus(StatusEmail.FALHA);
        mensagens.save(depois);
        enviar(post("/api/v1/eventos/" + ev.id() + "/emails/reenviar-falhas"), gestor, "")
                .andExpect(status().isOk()).andExpect(jsonPath("$.reenviados", is(1)));
        assertThat(mensagens.findById(m.getId()).orElseThrow().getStatus()).isEqualTo(StatusEmail.PENDENTE);
        mensagens.delete(mensagens.findById(m.getId()).orElseThrow());
    }

    // ------------------------------------------------------------------

    record Evento(Long id, String slug, String titulo) {
    }

    private Evento evento(String valor, int diasAteInicio) throws Exception {
        LocalDateTime inicio = LocalDateTime.now().plusDays(diasAteInicio).withNano(0);
        String titulo = "Evento e-mail " + UUID.randomUUID().toString().substring(0, 8);
        String json = """
                {"unidadeId":%d,"titulo":"%s","tipo":"PALESTRA","modalidade":"PRESENCIAL",
                 "dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,"local":"Auditório",
                 "permiteListaEspera":false,"gratuito":%s,"valorBase":%s,"instrucoesPagamento":"PIX: chave@teste",
                 "horasLimiteCancelamento":24,"frequenciaMinimaCertificado":75,"publico":true}"""
                .formatted(ceilandia.getId(), titulo, inicio, inicio.plusHours(3), valor == null, valor);
        Long id = ((Number) JsonPath.read(enviar(post("/api/v1/eventos"), gestor, json)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        String publicado = enviar(post("/api/v1/eventos/" + id + "/publicar"), gestor, "").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new Evento(id, JsonPath.read(publicado, "$.slug"), titulo);
    }

    private String inscrever(String slug, String cpf) throws Exception {
        String categorias = obter("/api/v1/categorias-participante", admin).andReturn().getResponse()
                .getContentAsString();
        List<Number> ids = JsonPath.read(categorias, "$[?(@.codigo == 'PUBLICO_GERAL')].id");
        String dados = """
                {"participante":{"nomeCompleto":"Pessoa %s","cpf":"%s","email":"%s@teste.local"},
                 "categoriaId":%d,"aceiteLgpd":true}""".formatted(cpf, cpf, cpf, ids.get(0).longValue());
        String r = mvc.perform(multipart("/api/v1/publico/eventos/" + slug + "/inscricoes")
                .file(new MockMultipartFile("dados", "", "application/json", dados.getBytes())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(r, "$.codigo");
    }

    private List<EmailMensagem> daInscricao(String codigo) {
        Long id = inscricoes.findByCodigo(codigo).orElseThrow().getId();
        return mensagens.findAll().stream().filter(m -> id.equals(m.getInscricaoId())).toList();
    }

    private EmailMensagem unica(String codigo, FinalidadeEmail f) {
        List<EmailMensagem> l = daInscricao(codigo).stream().filter(m -> m.getFinalidade() == f).toList();
        assertThat(l).as("e-mail %s da inscricao %s; havia: %s", f, codigo,
                daInscricao(codigo).stream().map(EmailMensagem::getFinalidade).toList()).hasSize(1);
        return l.get(0);
    }

    private MimeMessage recebidaPor(String email) throws Exception {
        return Arrays.stream(smtp.getReceivedMessages()).filter(m -> {
            try {
                return Arrays.stream(m.getAllRecipients()).anyMatch(a -> a.toString().contains(email));
            } catch (Exception e) {
                return false;
            }
        }).findFirst().orElseThrow(() -> new AssertionError("Nenhum e-mail para " + email));
    }

    private Long idInscricao(Long eventoId, String codigo) throws Exception {
        String json = obter("/api/v1/eventos/" + eventoId + "/inscricoes?termo=" + codigo, gestor)
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.content[0].id")).longValue();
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
}
