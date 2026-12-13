package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.hamcrest.Matchers;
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
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.AuditoriaRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "api.arquivos.diretorio=target/arquivos-teste" })
class RelatorioEventoIntegrationTest {

    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR = "gestor.relatorio@teste.local";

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
    private AuditoriaRepository auditorias;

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
            u.setNome("Gestor relatório");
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
    void indicadoresArrecadacaoDescontosPresencaEExportacao() throws Exception {
        Long ev = eventoPago();
        String base = "/api/v1/eventos/" + ev;
        enviar(post(base + "/regras-desconto"), gestor, """
                {"nome":"Cupom OAB10","tipo":"PERCENTUAL","valor":10,"criterio":"CUPOM","codigoCupom":"OAB10",
                 "cumulativa":true}""").andExpect(status().isCreated());
        LocalDateTime d = LocalDateTime.now().plusDays(30).withHour(9).withMinute(0).withSecond(0).withNano(0);
        Long sessao = id(enviar(post(base + "/sessoes"), gestor,
                "{\"titulo\":\"Abertura\",\"inicio\":\"%s\",\"fim\":\"%s\",\"cargaHoraria\":null}".formatted(d,
                        d.plusHours(2))).andExpect(status().isCreated()));
        enviar(post(base + "/publicar"), gestor, "").andExpect(status().isOk());
        String slug = JsonPath.read(obter(base, gestor).andReturn().getResponse().getContentAsString(), "$.slug");

        // tres inscricoes de 200,00: uma com cupom (180,00), duas sem
        Long ana = inscrever(slug, "Ana Cupom", "OAB10");
        Long bruno = inscrever(slug, "Bruno Pago", null);
        inscrever(slug, "Carla Pendente", null);
        // Ana e Bruno pagam (registro da equipe ja entra confirmado)
        pagar(base, ana, "180.00");
        pagar(base, bruno, "200.00");
        enviar(post(base + "/presencas/lote"), gestor,
                "{\"sessaoId\":%d,\"presente\":true,\"inscricaoIds\":[%d]}".formatted(sessao, ana))
                .andExpect(status().isOk());

        obter(base + "/relatorios", gestor).andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.inscritos", is(3)))
                .andExpect(jsonPath("$.indicadores.confirmados", is(2)))
                .andExpect(jsonPath("$.indicadores.pendentesPagamento", is(1)))
                .andExpect(jsonPath("$.indicadores.capacidade", is(100)))
                .andExpect(jsonPath("$.indicadores.vagasRestantes", is(97)))
                .andExpect(jsonPath("$.financeiro.gratuito", is(false)))
                .andExpect(jsonPath("$.financeiro.previsto", is(580.0)))
                .andExpect(jsonPath("$.financeiro.confirmado", is(380.0)))
                .andExpect(jsonPath("$.financeiro.aReceber", is(200.0)))
                .andExpect(jsonPath("$.financeiro.descontos", is(20.0)))
                .andExpect(jsonPath("$.porStatus.CONFIRMADA", is(2)))
                .andExpect(jsonPath("$.porCategoria", hasSize(1)))
                .andExpect(jsonPath("$.porCategoria[0].inscritos", is(3)))
                .andExpect(jsonPath("$.descontos", hasSize(1)))
                .andExpect(jsonPath("$.descontos[0].regra", is("Cupom OAB10")))
                .andExpect(jsonPath("$.descontos[0].usos", is(1)))
                .andExpect(jsonPath("$.descontos[0].total", is(20.0)))
                .andExpect(jsonPath("$.presencaPorSessao", hasSize(1)))
                .andExpect(jsonPath("$.presencaPorSessao[0].presentes", is(1)))
                .andExpect(jsonPath("$.presencaPorSessao[0].percentual", is(50)))
                .andExpect(jsonPath("$.inscricoesPorDia[0].quantidade", is(3)));

        // lista de eventos traz vagas ocupadas e arrecadacao
        String titulo = JsonPath.read(obter(base, gestor).andReturn().getResponse().getContentAsString(), "$.titulo");
        String lista = obter("/api/v1/eventos?termo=" + titulo.substring(titulo.length() - 8) + "&size=50", gestor)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Object> deste = JsonPath.read(lista, "$.content[?(@.id == " + ev + ")]");
        assertThat(deste).hasSize(1);
        assertThat(((Number) JsonPath.<List<Object>>read(lista, "$.content[?(@.id == " + ev + ")].ocupadas")
                .get(0)).longValue()).isEqualTo(3);
        assertThat(((Number) JsonPath.<List<Object>>read(lista, "$.content[?(@.id == " + ev + ")].arrecadado")
                .get(0)).doubleValue()).isEqualTo(380.0);

        // planilha com uma aba por relatorio, e a exportacao fica auditada
        long antes = auditorias.count();
        byte[] xlsx = mvc.perform(get(base + "/relatorios/exportar").header("Authorization", "Bearer " + gestor))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", Matchers.containsString(".xlsx")))
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            List<String> abas = new ArrayList<>();
            wb.forEach(s -> abas.add(s.getSheetName()));
            assertThat(abas).contains("Resumo", "Por categoria", "Descontos", "Presença por sessão", "Certificados");
            Sheet descontos = wb.getSheet("Descontos");
            assertThat(descontos.getRow(1).getCell(0).getStringCellValue()).isEqualTo("Cupom OAB10");
        }
        assertThat(auditorias.count()).isGreaterThan(antes);
        assertThat(auditorias.findAll().stream().anyMatch(a -> a.getAcao() == AcaoAuditoria.EXPORTACAO
                && ev.equals(a.getEntidadeId()))).isTrue();

        // outra unidade nao ve; sem login, 401
        obter(base + "/relatorios", outroGestor()).andExpect(status().isForbidden());
        mvc.perform(get(base + "/relatorios")).andExpect(status().isUnauthorized());
    }

    private void pagar(String base, Long inscricao, String valor) throws Exception {
        mvc.perform(multipart(base + "/inscricoes/" + inscricao + "/pagamentos")
                .file(new MockMultipartFile("dados", "", "application/json",
                        ("{\"valor\":" + valor + ",\"forma\":\"PIX\",\"observacao\":null}").getBytes()))
                .header("Authorization", "Bearer " + gestor)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CONFIRMADA")));
    }

    private Long eventoPago() throws Exception {
        LocalDateTime inicio = LocalDateTime.now().plusDays(30).withHour(8).withMinute(0).withSecond(0).withNano(0);
        String json = """
                {"unidadeId":%d,"titulo":"Relatório %s","tipo":"CONGRESSO","modalidade":"PRESENCIAL",
                 "dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,"capacidade":100,"local":"Auditório",
                 "permiteListaEspera":false,"gratuito":false,"valorBase":200.00,"horasLimiteCancelamento":24,
                 "frequenciaMinimaCertificado":75,"publico":true}"""
                .formatted(ceilandia.getId(), UUID.randomUUID().toString().substring(0, 8), inicio,
                        inicio.plusHours(8));
        return id(enviar(post("/api/v1/eventos"), gestor, json).andExpect(status().isCreated()));
    }

    private Long inscrever(String slug, String nome, String cupom) throws Exception {
        String cpf = InscricaoEventoIntegrationTest.cpf();
        String categorias = obter("/api/v1/categorias-participante", admin).andReturn().getResponse()
                .getContentAsString();
        List<Number> ids = JsonPath.read(categorias, "$[?(@.codigo == 'PUBLICO_GERAL')].id");
        String dados = """
                {"participante":{"nomeCompleto":"%s","cpf":"%s","email":"%s@teste.local"},
                 "categoriaId":%d,"aceiteLgpd":true,"cupom":%s}""".formatted(nome, cpf, cpf,
                ids.get(0).longValue(), cupom == null ? "null" : "\"" + cupom + "\"");
        String r = mvc.perform(multipart("/api/v1/publico/eventos/" + slug + "/inscricoes")
                .file(new MockMultipartFile("dados", "", "application/json", dados.getBytes())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String codigo = JsonPath.read(r, "$.codigo");
        return inscricoes.findByCodigo(codigo).orElseThrow().getId();
    }

    private String outroGestor() throws Exception {
        String email = "gestor.outra.relatorio@teste.local";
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
            u.setNome("Gestor de outra unidade (relatório)");
            u.setEmail(email);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(outra));
            usuarioRepository.save(u);
        }
        return token(email, SENHA);
    }

    private Long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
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
