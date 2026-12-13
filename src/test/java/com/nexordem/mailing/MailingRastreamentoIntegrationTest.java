package com.nexordem.mailing;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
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
import com.icegreen.greenmail.util.ServerSetupTest;
import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.mailing.repository.CampanhaEnvioRepository;
import com.nexordem.mailing.service.DisparoCampanhaService;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.service.FilaEmailService;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

/** Fase 7: pixel de abertura, cliques sem open redirect, relatorio, visao geral, calendario e historico. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MailingRastreamentoIntegrationTest {

    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    private static final String SENHA = "Senha#Rastreio1";
    private static final String GESTOR = "gestor.rastreio@teste.local";
    private static final String API = "/api/v1/mailing";
    private static final String PUB = "/api/v1/publico/mailing";
    private static final String HTML = "<html><body><p>Olá, {{contato.primeiroNome}}!</p>"
            + "<a href=\\\"https://exemplo.org/noticia?a=1&amp;b=2\\\">Notícia</a>"
            + "<a href=\\\"https://exemplo.org/agenda\\\">Agenda</a>"
            + "<a href=\\\"mailto:ola@exemplo.org\\\">Fale</a>"
            + "<a href=\\\"{{link.descadastro}}\\\">Sair</a></body></html>";
    private static final Pattern RASTREADO = Pattern.compile("/api/v1/publico/mailing/r/([\\w-]+)/(\\d+)");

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
    private CampanhaEnvioRepository envios;

    private Unidade ceilandia;
    private String gestor;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        if (!usuarioRepository.existsByEmailIgnoreCase(GESTOR)) {
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome("Gestor Rastreio");
            u.setEmail(GESTOR);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(ceilandia));
            usuarioRepository.save(u);
        }
        gestor = login(GESTOR, SENHA);
        enviar(put(API + "/configuracao?unidadeId=" + ceilandia.getId()),
                "{\"limitePorMinuto\":1000,\"limitePorHora\":50000}").andExpect(status().isOk());
    }

    @Test
    void aberturaCliqueERelatorio() throws Exception {
        String s = sufixo();
        Long cat = categoria("Rastreio " + s);
        Long ana = contato(cat, "Ana", "ana." + s + "@x.com");
        contato(cat, "Bia", "bia." + s + "@x.com");
        contato(cat, "Caio", "caio." + s + "@x.com");
        Long campanha = disparar("Rastreada " + s, cat, true);

        String html = html(recebido("ana." + s + "@x.com"));
        String token = envios.findAll().stream()
                .filter(e -> e.getCampanhaId().equals(campanha) && e.getEmail().equals("ana." + s + "@x.com"))
                .findFirst().orElseThrow().getTokenRastreio();
        assertThat(html).contains(PUB + "/t/o/" + token + ".gif")
                .doesNotContain("https://exemplo.org/noticia").doesNotContain("https://exemplo.org/agenda")
                .contains("mailto:ola@exemplo.org").contains("/m/descadastro/" + token);
        Matcher m = RASTREADO.matcher(html);
        assertThat(m.find()).isTrue();
        String linkNoticia = m.group(2);

        // pixel: sempre devolve o gif; token desconhecido nao conta
        mvc.perform(get(PUB + "/t/o/" + token + ".gif")).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_GIF));
        mvc.perform(get(PUB + "/t/o/" + token + ".gif")).andExpect(status().isOk());
        mvc.perform(get(PUB + "/t/o/token-desconhecido-0000000.gif")).andExpect(status().isOk());

        // clique leva ao link original (com o &amp; decodificado)
        mvc.perform(get(PUB + "/r/" + token + "/" + linkNoticia).header("User-Agent", "Teste/1.0"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://exemplo.org/noticia?a=1&b=2"));
        // link de outra campanha ou inexistente: 404 (sem open redirect)
        mvc.perform(get(PUB + "/r/" + token + "/999999999")).andExpect(status().isNotFound());
        Long outra = disparar("Outra " + s, cat, true);
        String htmlBia = html(recebido("bia." + s + "@x.com"));
        Matcher mb = RASTREADO.matcher(htmlBia);
        assertThat(mb.find()).isTrue();
        mvc.perform(get(PUB + "/r/" + token + "/" + mb.group(2))).andExpect(status().isNotFound());
        assertThat(outra).isNotNull();

        // Bia so clicou (imagens bloqueadas): conta como abertura tambem
        String tokenBia = envios.findAll().stream()
                .filter(e -> e.getCampanhaId().equals(campanha) && e.getEmail().equals("bia." + s + "@x.com"))
                .findFirst().orElseThrow().getTokenRastreio();
        mvc.perform(get(PUB + "/r/" + tokenBia + "/" + linkNoticia)).andExpect(status().isFound());

        obter(API + "/campanhas/" + campanha + "/relatorio").andExpect(status().isOk())
                .andExpect(jsonPath("$.enviados", is(3))).andExpect(jsonPath("$.aberturasUnicas", is(2)))
                .andExpect(jsonPath("$.aberturasTotais", is(3))).andExpect(jsonPath("$.cliquesUnicos", is(2)))
                .andExpect(jsonPath("$.taxaAbertura", is(66.7))).andExpect(jsonPath("$.taxaCliquesPorAbertura", is(100.0)))
                .andExpect(jsonPath("$.granularidade", is("HORA"))).andExpect(jsonPath("$.linhaDoTempo", hasSize(24)))
                .andExpect(jsonPath("$.links[0].url", is("https://exemplo.org/noticia?a=1&b=2")))
                .andExpect(jsonPath("$.links[0].cliques", is(2))).andExpect(jsonPath("$.links[0].pessoas", is(2)));
        obter(API + "/campanhas/" + campanha).andExpect(jsonPath("$.totalAberturas", is(2)))
                .andExpect(jsonPath("$.totalCliques", is(2)));

        // lista filtrada e planilha
        obter(API + "/campanhas/" + campanha + "/destinatarios?interacao=NAO_ABRIU")
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].email", is("caio." + s + "@x.com")));
        obter(API + "/campanhas/" + campanha + "/destinatarios/exportar?interacao=CLICOU").andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"campanha-" + campanha + "-destinatarios.xlsx\""));

        // reenvio so para quem nao abriu (Caio)
        enviar(post(API + "/campanhas/" + campanha + "/reenviar-nao-abriram"), "").andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome", is("Reenvio: Rastreada " + s)))
                .andExpect(jsonPath("$.tipoDestinatario", is("CONTATOS")))
                .andExpect(jsonPath("$.status", is("RASCUNHO"))).andExpect(jsonPath("$.contatos", hasSize(1)))
                .andExpect(jsonPath("$.contatos[0].email", is("caio." + s + "@x.com")));

        // ficha do contato, visao geral e calendario
        obter(API + "/contatos/" + ana + "/campanhas").andExpect(jsonPath("$[*].campanha", hasItem("Rastreada " + s)))
                .andExpect(jsonPath("$[?(@.campanhaId == " + campanha + ")].totalAberturas", hasItem(2)));
        obter(API + "/visao-geral?unidadeId=" + ceilandia.getId() + "&dias=30").andExpect(status().isOk())
                .andExpect(jsonPath("$.serie", hasSize(30)))
                .andExpect(jsonPath("$.recentes[*].id", hasItem(campanha.intValue())))
                .andExpect(jsonPath("$.categorias[*].nome", hasItem("Rastreio " + s)));
        LocalDate hoje = LocalDate.now();
        obter(API + "/campanhas/calendario?unidadeId=" + ceilandia.getId() + "&de=" + hoje.withDayOfMonth(1) + "&ate="
                + hoje.withDayOfMonth(hoje.lengthOfMonth()))
                .andExpect(jsonPath("$[*].id", hasItem(campanha.intValue())));
        obter(API + "/campanhas/calendario?unidadeId=" + ceilandia.getId() + "&de=2026-01-01&ate=2026-12-31")
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void semRastreamentoOsLinksFicamDiretos() throws Exception {
        String s = sufixo();
        Long cat = categoria("Direto " + s);
        contato(cat, "Duda", "duda." + s + "@x.com");
        Long campanha = disparar("Direta " + s, cat, false);
        String html = html(recebido("duda." + s + "@x.com"));
        assertThat(html).contains("https://exemplo.org/agenda").doesNotContain("/t/o/").doesNotContain("/mailing/r/");
        obter(API + "/campanhas/" + campanha + "/relatorio").andExpect(jsonPath("$.rastrearAberturas", is(false)))
                .andExpect(jsonPath("$.links", hasSize(0)));
    }

    // ------------------------------------------------------------------ apoio

    private Long disparar(String nome, Long categoria, boolean rastrear) throws Exception {
        String r = enviar(post(API + "/campanhas"), """
                {"unidadeId":%d,"nome":"%s","assunto":"Oi {{contato.primeiroNome}}","remetenteNome":"Subseção",
                 "rastrearAberturas":%s,"rastrearCliques":%s,"tipoDestinatario":"CATEGORIAS","categoriaIds":[%d]}"""
                .formatted(ceilandia.getId(), nome, rastrear, rastrear, categoria))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long id = ((Number) JsonPath.read(r, "$.id")).longValue();
        enviar(put(API + "/campanhas/" + id + "/conteudo"), "{\"html\":\"" + HTML + "\"}").andExpect(status().isOk());
        enviar(post(API + "/campanhas/" + id + "/enviar"), "").andExpect(status().isOk());
        smtp.reset();
        disparo.ciclo();
        fila.processarFila();
        disparo.depoisDaFila();
        return id;
    }

    /** Parte HTML ja decodificada (sem quoted-printable). */
    private static String html(Part p) throws Exception {
        if (p.isMimeType("text/html")) {
            return (String) p.getContent();
        }
        if (p.getContent() instanceof Multipart mp) {
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart b = mp.getBodyPart(i);
                String h = html(b);
                if (h != null) {
                    return h;
                }
            }
        }
        return null;
    }

    private MimeMessage recebido(String para) {
        return Arrays.stream(smtp.getReceivedMessages()).filter(m -> {
            try {
                return ((InternetAddress) m.getAllRecipients()[0]).getAddress().equals(para);
            } catch (Exception e) {
                return false;
            }
        }).findFirst().orElseThrow(() -> new AssertionError("Nada recebido por " + para));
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

    private static String sufixo() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private String login(String email, String senha) throws Exception {
        String r = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}")).andExpect(status().isOk())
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
