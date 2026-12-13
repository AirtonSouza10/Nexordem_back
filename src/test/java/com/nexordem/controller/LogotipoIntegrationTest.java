package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import javax.imageio.ImageIO;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.AuditoriaRepository;
import com.nexordem.repository.LogotipoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LogotipoIntegrationTest {

    private static final String ADMIN = "admin@teste.local";
    private static final String ADMIN_SENHA = "SenhaAdminTeste#1";
    private static final String GESTOR = "gestor.logos@teste.local";
    private static final String SENHA = "Senha#Gestor1";

    private static final String SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 300 100\">"
            + "<script>alert(1)</script><rect width=\"300\" height=\"100\" fill=\"#0B1B3F\" onload=\"x()\"/></svg>";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private LogotipoRepository logotipoRepository;
    @Autowired
    private AuditoriaRepository auditoriaRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Unidade sede;
    private Unidade subsecao;
    private Unidade outra;

    @BeforeEach
    void preparar() {
        logotipoRepository.deleteAll();
        sede = unidadeRepository.findAll().stream()
                .filter(u -> u.getTipo() == TipoUnidade.SEDE && u.getNome().equals("OAB/DF - Sede")).findFirst()
                .orElseThrow();
        subsecao = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        outra = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Subseção Logos Teste"))
                .findFirst().orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setNome("Subseção Logos Teste");
                    u.setTipo(TipoUnidade.SUBSECAO);
                    u.setUnidadePai(sede);
                    return unidadeRepository.save(u);
                });
        assertThat(subsecao.getUnidadePai()).isNotNull();
        if (!usuarioRepository.existsByEmailIgnoreCase(GESTOR)) {
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome("Gestor Logos");
            u.setEmail(GESTOR);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(subsecao));
            usuarioRepository.save(u);
        }
    }

    @Test
    void svgESanitizadoGanhaPngEEServidoComCsp() throws Exception {
        String admin = token(ADMIN, ADMIN_SENHA);
        String json = mvc.perform(upload(admin, "logo.svg", "image/svg+xml", SVG.getBytes(StandardCharsets.UTF_8))
                .param("variante", "PRINCIPAL").param("unidadeId", subsecao.getId().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.formato").value("SVG"))
                .andExpect(jsonPath("$.padrao").value(true))
                .andExpect(jsonPath("$.larguraPx").value(300))
                .andExpect(jsonPath("$.avisos", hasSize(1)))
                .andReturn().getResponse().getContentAsString();

        String url = JsonPath.read(json, "$.url");
        String pngUrl = JsonPath.read(json, "$.pngUrl");
        assertThat(pngUrl).isNotEqualTo(url);

        String conteudo = mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/svg+xml"))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                .andReturn().getResponse().getContentAsString();
        assertThat(conteudo).contains("<rect").doesNotContain("script", "onload");

        byte[] png = mvc.perform(get(pngUrl)).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andReturn().getResponse().getContentAsByteArray();
        BufferedImage img = ImageIO.read(new java.io.ByteArrayInputStream(png));
        assertThat(img.getWidth()).isEqualTo(2000);
        assertThat(img.getHeight()).isEqualTo(667);
    }

    @Test
    void svgComTextoAvisaParaConverterEmCurvas() throws Exception {
        String admin = token(ADMIN, ADMIN_SENHA);
        String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 300 100\">"
                + "<text x=\"10\" y=\"50\" font-family=\"Georgia\">Instituto</text></svg>";
        mvc.perform(upload(admin, "texto.svg", "image/svg+xml", svg.getBytes(StandardCharsets.UTF_8))
                .param("variante", "PRINCIPAL")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.avisos", hasSize(1)))
                .andExpect(jsonPath("$.avisos[0]", containsString("converta os textos em curvas")));
    }

    @Test
    void rasterTemTipoRealValidadoEAvisoDeTamanho() throws Exception {
        String admin = token(ADMIN, ADMIN_SENHA);
        mvc.perform(upload(admin, "logo.png", "image/png", png(120, 40)).param("variante", "PRINCIPAL"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.formato").value("PNG"))
                .andExpect(jsonPath("$.unidadeId").doesNotExist())
                .andExpect(jsonPath("$.avisos[0]", containsString("120 px")));

        // extensao .png mas conteudo nao e imagem
        mvc.perform(upload(admin, "falso.png", "image/png", "<html>oi</html>".getBytes())
                .param("variante", "PRINCIPAL"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.codigo").value("TIPO_ARQUIVO_INVALIDO"));

        // acima de 2 MB
        mvc.perform(upload(admin, "grande.png", "image/png", new byte[2 * 1024 * 1024 + 1])
                .param("variante", "PRINCIPAL"))
                .andExpect(jsonPath("$.codigo").value("ARQUIVO_GRANDE"));
    }

    @Test
    void fallbackUnidadeSuperiorClienteENexordem() throws Exception {
        String admin = token(ADMIN, ADMIN_SENHA);
        String sub = subsecao.getId().toString();

        // nada cadastrado: Nexordem
        mvc.perform(get("/api/v1/publico/logotipos").param("unidadeId", sub))
                .andExpect(jsonPath("$.principal.origem").value("NEXORDEM"))
                .andExpect(jsonPath("$.principal.url").doesNotExist());

        mvc.perform(upload(admin, "cliente.png", "image/png", png(800, 200)).param("variante", "PRINCIPAL"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/publico/logotipos").param("unidadeId", sub))
                .andExpect(jsonPath("$.principal.origem").value("CLIENTE"));

        mvc.perform(upload(admin, "sede.png", "image/png", png(800, 200)).param("variante", "PRINCIPAL")
                .param("unidadeId", sede.getId().toString())).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/publico/logotipos").param("unidadeId", sub))
                .andExpect(jsonPath("$.principal.origem").value("UNIDADE_SUPERIOR"))
                .andExpect(jsonPath("$.principal.nome").value("sede"));

        String json = mvc.perform(upload(admin, "ceilandia.png", "image/png", png(800, 200))
                .param("variante", "PRINCIPAL").param("unidadeId", sub)).andReturn().getResponse()
                .getContentAsString();
        Integer id = JsonPath.read(json, "$.id");
        mvc.perform(get("/api/v1/publico/logotipos").param("unidadeId", sub))
                .andExpect(jsonPath("$.principal.origem").value("UNIDADE"))
                .andExpect(jsonPath("$.principal.logotipoId").value(id))
                .andExpect(jsonPath("$.fundoEscuro.origem").value("NEXORDEM"));

        // remover o da unidade volta para o da sede
        mvc.perform(delete("/api/v1/logotipos/" + id).header("Authorization", "Bearer " + admin))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/publico/logotipos").param("unidadeId", sub))
                .andExpect(jsonPath("$.principal.origem").value("UNIDADE_SUPERIOR"));
    }

    @Test
    void umPadraoPorVarianteETrocaDePadrao() throws Exception {
        String admin = token(ADMIN, ADMIN_SENHA);
        String sub = subsecao.getId().toString();
        String a = mvc.perform(upload(admin, "a.png", "image/png", png(800, 200)).param("variante", "SIMBOLO")
                .param("unidadeId", sub)).andReturn().getResponse().getContentAsString();
        String b = mvc.perform(upload(admin, "b.png", "image/png", png(800, 200)).param("variante", "SIMBOLO")
                .param("unidadeId", sub)).andExpect(jsonPath("$.padrao").value(false)).andReturn().getResponse()
                .getContentAsString();
        Integer idA = JsonPath.read(a, "$.id");
        Integer idB = JsonPath.read(b, "$.id");

        mvc.perform(patch("/api/v1/logotipos/" + idB + "/padrao").header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.padrao").value(true));
        mvc.perform(get("/api/v1/logotipos").param("unidadeId", sub).header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$[?(@.id == " + idA + ")].padrao").value(false))
                .andExpect(jsonPath("$[?(@.id == " + idB + ")].padrao").value(true));

        assertThat(auditoriaRepository.findAll()).anyMatch(r -> "Logotipo".equals(r.getEntidade())
                && idB.longValue() == r.getEntidadeId() && r.getAcao().name().equals("EDICAO"));

        // parceiros: varios, sem padrao
        mvc.perform(upload(admin, "p1.png", "image/png", png(800, 200)).param("variante", "PARCEIRO")
                .param("unidadeId", sub)).andExpect(jsonPath("$.padrao").value(false));
        mvc.perform(upload(admin, "p2.png", "image/png", png(800, 200)).param("variante", "PARCEIRO")
                .param("unidadeId", sub));
        mvc.perform(get("/api/v1/publico/logotipos").param("unidadeId", sub))
                .andExpect(jsonPath("$.parceiros", hasSize(2)));
    }

    @Test
    void gestorSoGerenciaAsSuasUnidades() throws Exception {
        String gestor = token(GESTOR, SENHA);
        mvc.perform(upload(gestor, "ok.png", "image/png", png(800, 200)).param("variante", "PRINCIPAL")
                .param("unidadeId", subsecao.getId().toString())).andExpect(status().isCreated());

        mvc.perform(upload(gestor, "outra.png", "image/png", png(800, 200)).param("variante", "PRINCIPAL")
                .param("unidadeId", outra.getId().toString())).andExpect(status().isForbidden());
        // logotipo geral do cliente: so super administrador
        mvc.perform(upload(gestor, "geral.png", "image/png", png(800, 200)).param("variante", "PRINCIPAL"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/logotipos").param("unidadeId", outra.getId().toString())
                .header("Authorization", "Bearer " + gestor)).andExpect(status().isForbidden());
        // efetivos: qualquer usuario logado
        mvc.perform(get("/api/v1/logotipos/efetivos").param("unidadeId", subsecao.getId().toString())
                .header("Authorization", "Bearer " + gestor))
                .andExpect(jsonPath("$.principal.origem").value("UNIDADE"))
                .andExpect(jsonPath("$.principal.url", not(containsString("http"))));
    }

    private MockMultipartHttpServletRequestBuilder upload(String token, String nome, String tipo, byte[] conteudo) {
        return (MockMultipartHttpServletRequestBuilder) multipart("/api/v1/logotipos")
                .file(new MockMultipartFile("arquivo", nome, tipo, conteudo))
                .header("Authorization", "Bearer " + token);
    }

    private static byte[] png(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private String token(String email, String senha) throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }
}
