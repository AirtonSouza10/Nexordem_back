package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.AuditoriaRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.utils.CpfUtilsTest;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ExportacaoIntegrationTest {

    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime() % 100_000_000L + 700_000_000L);
    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR = "gestor.f6@teste.local";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private AuditoriaRepository auditoriaRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Unidade unidade;
    private String gestor;

    @BeforeEach
    void preparar() throws Exception {
        Unidade sede = unidadeRepository.findAll().stream().filter(u -> u.getTipo() == TipoUnidade.SEDE).findFirst()
                .orElseThrow();
        unidade = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Gama F6")).findFirst()
                .orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setNome("Gama F6");
                    u.setTipo(TipoUnidade.SUBSECAO);
                    u.setUnidadePai(sede);
                    return unidadeRepository.save(u);
                });
        if (!usuarioRepository.existsByEmailIgnoreCase(GESTOR)) {
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome("Gestor F6");
            u.setEmail(GESTOR);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(unidade));
            usuarioRepository.save(u);
        }
        gestor = token(GESTOR, SENHA);
    }

    @Test
    void exportaComissoesDaUnidadeComResumoIntegrantesEUmaAbaPorComissao() throws Exception {
        String nomeComissao = "Exportação: Júri/Teste " + UUID.randomUUID().toString().substring(0, 6);
        Long comissao = id(enviar(post("/api/v1/unidades/" + unidade.getId() + "/comissoes"), gestor,
                "{\"nome\":\"" + nomeComissao + "\"}"));
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());
        String oab = String.valueOf(SEQ.incrementAndGet());
        Long presidente = id(enviar(post("/api/v1/pessoas"), gestor, "{\"nomeCompleto\":\"=Presidente Planilha\",\"cpf\":\""
                + cpf + "\",\"oabNumero\":\"" + oab + "\",\"tipo\":\"ADVOGADO\"}"));
        enviar(post("/api/v1/comissoes/" + comissao + "/vinculos"), gestor,
                "{\"pessoaId\":" + presidente + ",\"cargo\":\"PRESIDENTE\"}").andExpect(status().isCreated());
        long auditoriasAntes = auditoriaRepository.count();

        byte[] arquivo = obter("/api/v1/exportacao/unidades/" + unidade.getId() + "/comissoes", gestor)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", XLSX))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("comissoes-gama-f6-")))
                .andReturn().getResponse().getContentAsByteArray();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(arquivo))) {
            assertThat(wb.getSheet("Resumo")).isNotNull();
            Sheet integrantes = wb.getSheet("Integrantes");
            List<String> linha = linhaCom(integrantes, "=Presidente Planilha");
            assertThat(linha).contains("Presidente", "Advogado(a)", oab + "/DF");
            // CPF sempre mascarado; texto que parece formula continua texto
            assertThat(String.join(" ", linha)).doesNotContain(cpf);
            assertThat(integrantes.getRow(integrantes.getLastRowNum()).getCell(2).getCellType())
                    .isEqualTo(org.apache.poi.ss.usermodel.CellType.STRING);
            // aba da comissao com nome valido para o Excel (sem ":" e "/", ate 31 caracteres)
            boolean achouAba = false;
            for (Sheet s : wb) {
                if (s.getSheetName().startsWith("Exportação Júri")) {
                    achouAba = true;
                    assertThat(s.getSheetName().length()).isLessThanOrEqualTo(31);
                }
            }
            assertThat(achouAba).isTrue();
        }
        assertThat(auditoriaRepository.count()).isEqualTo(auditoriasAntes + 1);

        Long ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow().getId();
        obter("/api/v1/exportacao/unidades/" + ceilandia + "/comissoes", gestor).andExpect(status().isForbidden());
    }

    @Test
    void exportaPessoasEInscricoesComOsFiltrosDaTela() throws Exception {
        String nome = "Pessoa Export " + UUID.randomUUID().toString().substring(0, 6);
        String cpf = CpfUtilsTest.gerar(SEQ.incrementAndGet());
        Long pessoa = id(enviar(post("/api/v1/pessoas"), gestor,
                "{\"nomeCompleto\":\"" + nome + "\",\"cpf\":\"" + cpf + "\",\"tipo\":\"ESTUDANTE\"}"));
        Long comissao = id(enviar(post("/api/v1/unidades/" + unidade.getId() + "/comissoes"), gestor,
                "{\"nome\":\"Comissão Export " + UUID.randomUUID().toString().substring(0, 6) + "\"}"));
        enviar(post("/api/v1/comissoes/" + comissao + "/vinculos"), gestor,
                "{\"pessoaId\":" + pessoa + ",\"cargo\":\"ESTUDANTE\"}").andExpect(status().isCreated());

        byte[] pessoas = mvc.perform(get("/api/v1/exportacao/pessoas").param("termo", nome).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(pessoas))) {
            Sheet s = wb.getSheet("Pessoas");
            assertThat(s.getLastRowNum()).isEqualTo(1);
            List<String> linha = linhaCom(s, nome);
            assertThat(linha).contains("Estudante");
            assertThat(String.join(" ", linha)).doesNotContain(cpf);
        }

        byte[] inscricoes = obter("/api/v1/exportacao/inscricoes?status=APROVADO&comissaoId=" + comissao, gestor)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(inscricoes))) {
            Sheet s = wb.getSheet("Inscrições");
            assertThat(s.getLastRowNum()).isEqualTo(1);
            assertThat(linhaCom(s, nome)).contains("Aprovado", "Manual");
        }

        mvc.perform(get("/api/v1/exportacao/pessoas")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------

    private static List<String> linhaCom(Sheet sheet, String texto) {
        for (Row row : sheet) {
            List<String> valores = new ArrayList<>();
            row.forEach(c -> valores.add(c.toString()));
            if (valores.contains(texto)) {
                return valores;
            }
        }
        throw new AssertionError("Linha com '" + texto + "' nao encontrada em " + sheet.getSheetName());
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
