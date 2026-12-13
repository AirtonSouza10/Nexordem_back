package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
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
import com.icegreen.greenmail.util.ServerSetupTest;
import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.EnvioEmailRepository;
import com.nexordem.repository.EventoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.service.CampanhaEmailService;
import com.nexordem.service.FilaEmailService;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "api.arquivos.diretorio=target/arquivos-teste" })
class CampanhaEmailIntegrationTest {

    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR = "gestor.campanha@teste.local";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private InscricaoEventoRepository inscricoes;
    @Autowired
    private EventoRepository eventos;
    @Autowired
    private EnvioEmailRepository envios;
    @Autowired
    private FilaEmailService fila;
    @Autowired
    private CampanhaEmailService campanhas;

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
            u.setNome("Gestor campanha");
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
    void campanhaComFiltroPreviaAnexoDescadastroEAgendamento() throws Exception {
        Long ev = evento();
        LocalDateTime d = LocalDateTime.now().plusDays(10).withHour(9).withMinute(0).withSecond(0).withNano(0);
        Long sessao = sessao(ev, d, d.plusHours(2));
        String slug = slug(ev);
        String cpfAna = InscricaoEventoIntegrationTest.cpf();
        String cpfBruno = InscricaoEventoIntegrationTest.cpf();
        Long idAna = inscricoes.findByCodigo(inscrever(slug, "Ana Presente", cpfAna)).orElseThrow().getId();
        Long idBruno = inscricoes.findByCodigo(inscrever(slug, "Bruno Ausente", cpfBruno)).orElseThrow().getId();
        enviar(post("/api/v1/eventos/" + ev + "/presencas/lote"), gestor,
                "{\"sessaoId\":%d,\"presente\":true,\"inscricaoIds\":[%d]}".formatted(sessao, idAna))
                .andExpect(status().isOk());
        String cpfPaula = palestrante(ev, sessao);
        jaComecou(ev);
        String cert = enviar(post("/api/v1/eventos/" + ev + "/certificados/emitir-um"), gestor,
                "{\"inscricaoId\":" + idAna + "}").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        String codigoCert = JsonPath.read(cert, "$.codigo");
        fila.processarFila();
        smtp.reset();

        String base = "/api/v1/eventos/" + ev + "/envios-email";
        // presentes + palestrantes, com certificado: Paula fica de fora
        enviar(post(base + "/destinatarios?anexarCertificado=true"), gestor,
                "{\"grupos\":[\"PRESENTES\",\"PALESTRANTES\"]}").andExpect(status().isOk())
                .andExpect(jsonPath("$.recebem", is(1))).andExpect(jsonPath("$.ignorados", is(1)))
                .andExpect(jsonPath("$.destinatarios[0].nome", is("Ana Presente")))
                .andExpect(jsonPath("$.destinatarios[1].motivo", is("Sem certificado válido")));
        enviar(post(base + "/destinatarios"), gestor, "{\"grupos\":[\"AUSENTES\"]}")
                .andExpect(jsonPath("$.recebem", is(1)))
                .andExpect(jsonPath("$.destinatarios[0].nome", is("Bruno Ausente")));
        // escolha manual soma ao grupo
        enviar(post(base + "/destinatarios"), gestor,
                "{\"grupos\":[\"AUSENTES\"],\"inscricaoIds\":[%d]}".formatted(idAna))
                .andExpect(jsonPath("$.recebem", is(2)));

        // previa com os dados de verdade da Ana
        String corpo = "<p>Olá, {{participante.primeiroNome}}! Código: {{certificado.codigo}}</p>";
        enviar(post(base + "/pre-visualizar"), gestor, """
                {"filtro":{"grupos":["PRESENTES"]},"assunto":"Obrigado, {{participante.primeiroNome}}",
                 "corpoHtml":"%s","anexarCertificado":true}""".formatted(corpo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.assunto", is("Obrigado, Ana")))
                .andExpect(jsonPath("$.html", containsString("Olá, Ana! Código: " + codigoCert)))
                .andExpect(jsonPath("$.html", containsString("Não quero mais receber comunicados")))
                .andExpect(jsonPath("$.html", not(containsString("NEXLINK"))));

        // anexo extra
        byte[] pdf;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            doc.save(out);
            pdf = out.toByteArray();
        }
        String anexo = mvc.perform(multipart(base + "/anexos")
                .file(new MockMultipartFile("arquivo", "programacao.pdf", "application/pdf", pdf))
                .header("Authorization", "Bearer " + gestor)).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        String anexoId = JsonPath.read(anexo, "$.id");

        // envia agora: confirmados + palestrantes (3 pessoas), com o PDF extra
        String criado = enviar(post(base), gestor, """
                {"filtro":{"grupos":["CONFIRMADOS","PALESTRANTES"]},"assunto":"Material do evento",
                 "corpoHtml":"<p>Olá, {{participante.primeiroNome}}. Segue o material.</p>",
                 "anexarCertificado":false,"anexos":["%s"]}""".formatted(anexoId))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status", is("ENVIANDO")))
                .andExpect(jsonPath("$.totalDestinatarios", is(3))).andExpect(jsonPath("$.pendentes", is(3)))
                .andExpect(jsonPath("$.anexos[0].nome", is("programacao.pdf"))).andReturn().getResponse()
                .getContentAsString();
        Long envio = ((Number) JsonPath.read(criado, "$.id")).longValue();
        fila.processarFila();
        campanhas.encerrarConcluidas();
        obter(base + "/" + envio, gestor).andExpect(jsonPath("$.status", is("CONCLUIDO")))
                .andExpect(jsonPath("$.enviados", is(3))).andExpect(jsonPath("$.pendentes", is(0)));
        obter(base + "/" + envio + "/mensagens", gestor).andExpect(jsonPath("$.content", hasSize(3)));
        obter(base, gestor).andExpect(jsonPath("$", hasSize(1)));

        List<MimeMessage> recebidos = Arrays.stream(smtp.getReceivedMessages()).filter(m -> {
            try {
                return "Material do evento".equals(m.getSubject());
            } catch (Exception e) {
                return false;
            }
        }).toList();
        assertThat(recebidos).hasSize(3);
        MimeMessage paraAna = recebidos.stream().filter(m -> destinatario(m).contains(cpfAna)).findFirst()
                .orElseThrow();
        assertThat(paraAna.getHeader("List-Unsubscribe")).isNotNull();
        List<String> nomes = new ArrayList<>();
        String html = html(paraAna, nomes);
        assertThat(html).contains("Olá, Ana. Segue o material.");
        assertThat(nomes).contains("programacao.pdf");

        // descadastro pelo link do e-mail
        Matcher link = Pattern.compile("/descadastro/([\\w.\\-]+)").matcher(html);
        assertThat(link.find()).isTrue();
        String tokenDescadastro = link.group(1);
        mvc.perform(get("/api/v1/publico/descadastro/" + tokenDescadastro)).andExpect(status().isOk())
                .andExpect(jsonPath("$.descadastrado", is(false)))
                .andExpect(jsonPath("$.email", not(containsString(cpfAna))));
        mvc.perform(get("/api/v1/publico/descadastro/" + tokenDescadastro + "x")).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/publico/descadastro/" + tokenDescadastro)).andExpect(status().isOk())
                .andExpect(jsonPath("$.descadastrado", is(true)));
        enviar(post(base + "/destinatarios"), gestor, "{\"grupos\":[\"CONFIRMADOS\"]}")
                .andExpect(jsonPath("$.recebem", is(1)))
                .andExpect(jsonPath("$.destinatarios[1].motivo", is("Pediu para não receber comunicados")));

        // agendamento: no passado nao pode; agendada pode ser cancelada
        String agendada = """
                {"filtro":{"grupos":["PALESTRANTES"]},"assunto":"Lembrete aos palestrantes",
                 "corpoHtml":"<p>Até amanhã!</p>","agendadoPara":"%s"}""";
        enviar(post(base), gestor, agendada.formatted(LocalDateTime.now().minusHours(1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("AGENDAMENTO_INVALIDO")));
        String a1 = enviar(post(base), gestor, agendada.formatted(LocalDateTime.now().plusDays(1).withNano(0)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status", is("AGENDADO")))
                .andExpect(jsonPath("$.totalDestinatarios", is(0))).andReturn().getResponse().getContentAsString();
        Long idA1 = ((Number) JsonPath.read(a1, "$.id")).longValue();
        enviar(post(base + "/" + idA1 + "/cancelar"), gestor, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CANCELADO")));
        enviar(post(base + "/" + idA1 + "/cancelar"), gestor, "").andExpect(status().isUnprocessableEntity());

        // chegou a hora: o agendador comeca o envio
        String a2 = enviar(post(base), gestor, agendada.formatted(LocalDateTime.now().plusMinutes(5).withNano(0)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long idA2 = ((Number) JsonPath.read(a2, "$.id")).longValue();
        var env = envios.findById(idA2).orElseThrow();
        env.setAgendadoPara(LocalDateTime.now().minusMinutes(1));
        envios.saveAndFlush(env);
        assertThat(campanhas.iniciarAgendadas()).isEqualTo(1);
        assertThat(campanhas.iniciarAgendadas()).isZero();
        obter(base + "/" + idA2, gestor).andExpect(jsonPath("$.status", is("ENVIANDO")))
                .andExpect(jsonPath("$.totalDestinatarios", is(1)));
        fila.processarFila();
        campanhas.encerrarConcluidas();
        obter(base + "/" + idA2, gestor).andExpect(jsonPath("$.status", is("CONCLUIDO")));
        assertThat(Arrays.stream(smtp.getReceivedMessages())
                .filter(m -> destinatario(m).contains(cpfPaula)).count()).isGreaterThanOrEqualTo(2);

        // sem ninguem para receber
        enviar(post(base), gestor, """
                {"filtro":{"grupos":["LISTA_ESPERA"]},"assunto":"x","corpoHtml":"<p>x</p>"}""")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("SEM_DESTINATARIOS")));
        // gestor de outra unidade nao ve; sem login, 401; o admin ve tudo
        obter(base, outroGestor()).andExpect(status().isForbidden());
        mvc.perform(get(base)).andExpect(status().isUnauthorized());
        obter(base, admin).andExpect(status().isOk());
        assertThat(idBruno).isNotNull();
    }

    // ------------------------------------------------------------------ apoio

    private static String destinatario(MimeMessage m) {
        try {
            return Arrays.toString(m.getAllRecipients());
        } catch (Exception e) {
            return "";
        }
    }

    /** HTML da mensagem; os nomes dos anexos vao para a lista. */
    private static String html(Part p, List<String> anexos) throws Exception {
        if (p.getFileName() != null) {
            anexos.add(p.getFileName());
            return "";
        }
        if (p.isMimeType("text/html")) {
            return (String) p.getContent();
        }
        if (p.isMimeType("multipart/*")) {
            Multipart mp = (Multipart) p.getContent();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart b = mp.getBodyPart(i);
                sb.append(html(b, anexos));
            }
            return sb.toString();
        }
        return "";
    }

    private String outroGestor() throws Exception {
        String email = "gestor.outra.campanha@teste.local";
        if (!usuarioRepository.existsByEmailIgnoreCase(email)) {
            Unidade outra = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Taguatinga CE"))
                    .findFirst().orElseGet(() -> {
                        Unidade u = new Unidade();
                        u.setNome("Taguatinga CE");
                        u.setTipo(TipoUnidade.SUBSECAO);
                        u.setUnidadePai(ceilandia.getUnidadePai());
                        return unidadeRepository.save(u);
                    });
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome("Gestor de outra unidade");
            u.setEmail(email);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(outra));
            usuarioRepository.save(u);
        }
        return token(email, SENHA);
    }

    private void jaComecou(Long ev) {
        Evento e = eventos.findById(ev).orElseThrow();
        LocalDateTime inicio = LocalDateTime.now().minusDays(1);
        e.setDataFim(inicio.plusHours(6));
        e.setDataInicio(inicio);
        eventos.saveAndFlush(e);
    }

    private String palestrante(Long ev, Long sessao) throws Exception {
        String cpf = InscricaoEventoIntegrationTest.cpf();
        String pessoa = enviar(post("/api/v1/pessoas"), gestor, "{\"nomeCompleto\":\"Paula Palestrante\",\"cpf\":\""
                + cpf + "\",\"email\":\"" + cpf + "@teste.local\",\"tipo\":\"ADVOGADO\",\"oabNumero\":\""
                + cpf.substring(0, 6) + "\"}").andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        Number pessoaId = JsonPath.read(pessoa, "$.id");
        enviar(post("/api/v1/eventos/" + ev + "/equipe"), gestor,
                "{\"pessoaId\":%d,\"funcao\":\"PALESTRANTE\",\"sessaoId\":%d}".formatted(pessoaId.longValue(), sessao))
                .andExpect(status().isCreated());
        return cpf;
    }

    private Long evento() throws Exception {
        LocalDateTime inicio = LocalDateTime.now().plusDays(10).withHour(9).withMinute(0).withSecond(0).withNano(0);
        String titulo = "Evento campanha " + UUID.randomUUID().toString().substring(0, 8);
        String json = """
                {"unidadeId":%d,"titulo":"%s","tipo":"CURSO","modalidade":"PRESENCIAL",
                 "dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,"local":"Auditório",
                 "permiteListaEspera":false,"gratuito":true,"valorBase":null,
                 "horasLimiteCancelamento":24,"frequenciaMinimaCertificado":75,"publico":true}"""
                .formatted(ceilandia.getId(), titulo, inicio, inicio.plusHours(6));
        Long id = ((Number) JsonPath.read(enviar(post("/api/v1/eventos"), gestor, json)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        enviar(post("/api/v1/eventos/" + id + "/publicar"), gestor, "").andExpect(status().isOk());
        return id;
    }

    private String slug(Long ev) throws Exception {
        return JsonPath.read(obter("/api/v1/eventos/" + ev, gestor).andReturn().getResponse().getContentAsString(),
                "$.slug");
    }

    private Long sessao(Long ev, LocalDateTime inicio, LocalDateTime fim) throws Exception {
        String r = enviar(post("/api/v1/eventos/" + ev + "/sessoes"), gestor,
                "{\"titulo\":\"Palestra\",\"inicio\":\"%s\",\"fim\":\"%s\",\"cargaHoraria\":null}".formatted(inicio,
                        fim))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    private String inscrever(String slug, String nome, String cpf) throws Exception {
        String categorias = obter("/api/v1/categorias-participante", admin).andReturn().getResponse()
                .getContentAsString();
        List<Number> ids = JsonPath.read(categorias, "$[?(@.codigo == 'PUBLICO_GERAL')].id");
        String dados = """
                {"participante":{"nomeCompleto":"%s","cpf":"%s","email":"%s@teste.local"},
                 "categoriaId":%d,"aceiteLgpd":true}""".formatted(nome, cpf, cpf, ids.get(0).longValue());
        String r = mvc.perform(multipart("/api/v1/publico/eventos/" + slug + "/inscricoes")
                .file(new MockMultipartFile("dados", "", "application/json", dados.getBytes())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(r, "$.codigo");
    }

    private String token(String email, String senha) throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }

    private ResultActions enviar(MockHttpServletRequestBuilder req, String token, String json) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions obter(String url, String token) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + token));
    }
}
