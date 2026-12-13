package com.nexordem.mailing;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.nexordem.mailing.entidade.CampanhaEnvio;
import com.nexordem.mailing.repository.CampanhaEnvioRepository;
import com.nexordem.mailing.repository.SupressaoEmailRepository;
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
class MailingDescadastroIntegrationTest {

    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    private static final String SENHA = "Senha#Descad1";
    private static final String GESTOR = "gestor.descadastro@teste.local";
    private static final String API = "/api/v1/mailing";
    private static final String PUB = "/api/v1/publico/mailing";
    private static final String HTML = "<html><body><p>Olá, {{contato.primeiroNome}}!</p>"
            + "<a href=\\\"{{link.verNoNavegador}}\\\">Ver</a> <a href=\\\"{{link.descadastro}}\\\">Sair</a></body></html>";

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
    @Autowired
    private SupressaoEmailRepository supressao;
    @Autowired
    private com.nexordem.mailing.repository.RemetenteMailingRepository remetentes;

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
            u.setNome("Gestor Descadastro");
            u.setEmail(GESTOR);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(ceilandia));
            usuarioRepository.save(u);
        }
        gestor = login(GESTOR, SENHA);
        admin = login("admin@teste.local", "SenhaAdminTeste#1");
        configuracao(false);
    }

    @Test
    void linksDoEmailDescadastroPreferenciasEVersaoWeb() throws Exception {
        String s = sufixo();
        Long cat = categoria("Assinantes " + s);
        Long outra = categoria("Eventos " + s);
        Long ana = contato(cat, "Ana Lima", "ana." + s + "@x.com");
        contato(cat, "Beto Reis", "beto." + s + "@x.com");
        Long campanha = disparar("Boletim " + s, cat, null);

        MimeMessage msg = recebido("ana." + s + "@x.com");
        String tokenAna = token(campanha, "ana." + s + "@x.com");
        assertThat(msg.getHeader("List-Unsubscribe")[0])
                .isEqualTo("<http://localhost:8080/api/v1/publico/mailing/descadastro/" + tokenAna + "/um-clique>");
        assertThat(msg.getHeader("List-Unsubscribe-Post")[0]).isEqualTo("List-Unsubscribe=One-Click");
        assertThat(msg.getMessageID()).startsWith("<mailing." + campanha + ".").endsWith("@nexordem.local>");
        assertThat(GreenMailUtil.getBody(msg).replaceAll("=\\r?\\n", "")).contains("/m/descadastro/" + tokenAna).contains("/m/ver/" + tokenAna);

        // pagina publica
        mvc.perform(get(PUB + "/descadastro/" + tokenAna)).andExpect(status().isOk())
                .andExpect(jsonPath("$.emailMascarado", is("a***a@x.com".replace("a***a", "a***" + s.charAt(s.length() - 1)))))
                .andExpect(jsonPath("$.descadastrado", is(false))).andExpect(jsonPath("$.unidadeNome", is("Ceilândia")))
                .andExpect(jsonPath("$.categorias", hasSize(0)));
        mvc.perform(get(PUB + "/descadastro/token-que-nao-existe-123456")).andExpect(status().isNotFound());
        mvc.perform(get(PUB + "/descadastro/exemplo")).andExpect(jsonPath("$.exemplo", is(true)));
        mvc.perform(get(PUB + "/ver/" + tokenAna)).andExpect(status().isOk())
                .andExpect(jsonPath("$.html", containsString("Olá, Ana!")));

        // preferencias: so se a unidade permitir
        publico(post(PUB + "/preferencias/" + tokenAna), "{\"categoriaId\":" + outra + "}")
                .andExpect(status().isUnprocessableEntity());
        configuracao(true);
        mvc.perform(get(PUB + "/preferencias/" + tokenAna)).andExpect(jsonPath("$.categorias[*].id",
                hasItem(outra.intValue())));
        publico(post(PUB + "/preferencias/" + tokenAna), "{\"categoriaId\":" + outra + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoriaAtualId", is(outra.intValue())));
        obter(API + "/contatos/" + ana).andExpect(jsonPath("$.categoriaId", is(outra.intValue())));

        // descadastro: contato, supressao e contagem da campanha
        publico(post(PUB + "/descadastro/" + tokenAna), "{\"motivo\":\"Muitos e-mails\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.descadastrado", is(true)));
        publico(post(PUB + "/descadastro/" + tokenAna), "{}").andExpect(status().isOk());
        obter(API + "/contatos/" + ana).andExpect(jsonPath("$.status", is("DESCADASTRADO")));
        assertThat(supressao.existsByUnidadeIdAndEmail(ceilandia.getId(), "ana." + s + "@x.com")).isTrue();
        obter(API + "/campanhas/" + campanha).andExpect(jsonPath("$.totalDescadastros", is(1)));
        assertThat(envios.findByTokenRastreio(tokenAna).orElseThrow().getDescadastradoEm()).isNotNull();

        // um clique (RFC 8058) para o Beto
        String tokenBeto = token(campanha, "beto." + s + "@x.com");
        mvc.perform(post(PUB + "/descadastro/" + tokenBeto + "/um-clique")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).content("List-Unsubscribe=One-Click"))
                .andExpect(status().isOk());
        assertThat(supressao.existsByUnidadeIdAndEmail(ceilandia.getId(), "beto." + s + "@x.com")).isTrue();

        // a proxima campanha ja nao inclui os dois
        enviar(post(API + "/campanhas/destinatarios/contagem"),
                "{\"unidadeId\":%d,\"tipoDestinatario\":\"CATEGORIAS\",\"categoriaIds\":[%d,%d]}"
                        .formatted(ceilandia.getId(), cat, outra))
                .andExpect(jsonPath("$.total", is(0))).andExpect(jsonPath("$.descadastrados", is(2)));
    }

    @Test
    void remetenteSoDepoisDeConfirmado() throws Exception {
        String s = sufixo();
        String email = "comunicacao." + s + "@ceilandia.teste";
        String corpo = "{\"unidadeId\":%d,\"nome\":\"Comunicação\",\"email\":\"%s\"}".formatted(ceilandia.getId(), email);
        enviar(post(API + "/remetentes"), corpo).andExpect(status().isForbidden());
        smtp.reset();
        String r = mvc.perform(post(API + "/remetentes").header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificado", is(false))).andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(r, "$.id");

        Long cat = categoria("Remetente " + s);
        contato(cat, "Caio", "caio." + s + "@x.com");
        enviar(post(API + "/campanhas"), campanhaJson("R " + s, cat, email)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("REMETENTE_NAO_VERIFICADO")));

        fila.processarFila();
        MimeMessage verificacao = recebido(email);
        String link = remetentes.findByUnidadeIdAndEmail(ceilandia.getId(), email).orElseThrow().getTokenVerificacao();
        assertThat(GreenMailUtil.getBody(verificacao).replaceAll("=\\r?\\n", "")).contains("/m/remetente/" + link);
        mvc.perform(post(PUB + "/remetentes/confirmar/" + link)).andExpect(status().isOk())
                .andExpect(jsonPath("$.verificado", is(true)));
        obter(API + "/remetentes?unidadeId=" + ceilandia.getId())
                .andExpect(jsonPath("$[?(@.id == " + id + ")].verificado", hasItem(true)));

        Long campanha = disparar("R2 " + s, cat, email);
        MimeMessage msg = recebido("caio." + s + "@x.com");
        assertThat(((InternetAddress) msg.getFrom()[0]).getAddress()).isEqualTo(email);
        assertThat(msg.getMessageID()).endsWith("@ceilandia.teste>");
        assertThat(campanha).isNotNull();
    }

    @Test
    void retornosEDireitosDoTitular() throws Exception {
        String s = sufixo();
        Long cat = categoria("Titular " + s);
        Long dora = contato(cat, "Dora", "dora." + s + "@x.com");
        Long eva = contato(cat, "Eva", "eva." + s + "@x.com");
        Long campanha = disparar("T " + s, cat, null);

        // webhook sem segredo: nao existe
        mvc.perform(post(PUB + "/retornos").contentType(MediaType.APPLICATION_JSON)
                .content("[{\"tipo\":\"BOUNCE_PERMANENTE\",\"email\":\"eva." + s + "@x.com\"}]"))
                .andExpect(status().isNotFound());
        mvc.perform(post(PUB + "/retornos").header("X-Nexordem-Segredo", "segredo-retornos-teste")
                .contentType(MediaType.APPLICATION_JSON)
                .content("[{\"tipo\":\"BOUNCE_PERMANENTE\",\"email\":\"eva." + s + "@x.com\",\"token\":\""
                        + token(campanha, "eva." + s + "@x.com") + "\",\"detalhe\":\"550 user unknown\"}]"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", is(1)));
        obter(API + "/contatos/" + eva).andExpect(jsonPath("$.status", is("BOUNCE")));
        assertThat(envios.findByTokenRastreio(token(campanha, "eva." + s + "@x.com")).orElseThrow().getBounceEm())
                .isNotNull();

        // exportar
        obter(API + "/contatos/" + dora + "/titular").andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is("dora." + s + "@x.com")))
                .andExpect(jsonPath("$.campanhasRecebidas[0].campanha", is("T " + s)))
                .andExpect(jsonPath("$.campanhasRecebidas[0].situacao", is("ENVIADO")));
        // excluir a pedido do titular, mantendo o bloqueio
        mvc.perform(delete(API + "/contatos/" + dora + "/titular").header("Authorization", "Bearer " + gestor))
                .andExpect(status().isNoContent());
        obter(API + "/contatos/" + dora).andExpect(status().isNotFound());
        assertThat(supressao.existsByUnidadeIdAndEmail(ceilandia.getId(), "dora." + s + "@x.com")).isTrue();
        List<CampanhaEnvio> restantes = envios.findAll().stream().filter(e -> e.getCampanhaId().equals(campanha))
                .toList();
        assertThat(restantes).noneMatch(e -> e.getEmail().startsWith("dora."));
        assertThat(restantes).anyMatch(e -> e.getEmail().endsWith("@anonimo.invalid") && e.getNome() == null);
    }

    // ------------------------------------------------------------------ apoio

    private Long disparar(String nome, Long categoria, String remetente) throws Exception {
        String r = enviar(post(API + "/campanhas"), campanhaJson(nome, categoria, remetente))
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

    private String campanhaJson(String nome, Long categoria, String remetente) {
        return """
                {"unidadeId":%d,"nome":"%s","assunto":"Oi {{contato.primeiroNome}}","remetenteNome":"Subseção",
                 %s"tipoDestinatario":"CATEGORIAS","categoriaIds":[%d]}"""
                .formatted(ceilandia.getId(), nome, remetente == null ? "" : "\"remetenteEmail\":\"" + remetente + "\",",
                        categoria);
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

    private String token(Long campanha, String email) {
        return envios.findAll().stream().filter(e -> e.getCampanhaId().equals(campanha) && e.getEmail().equals(email))
                .findFirst().orElseThrow().getTokenRastreio();
    }

    private void configuracao(boolean trocar) throws Exception {
        enviar(put(API + "/configuracao?unidadeId=" + ceilandia.getId()),
                "{\"limitePorMinuto\":1000,\"limitePorHora\":50000,\"permitirTrocaCategoria\":" + trocar + "}")
                .andExpect(status().isOk());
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
