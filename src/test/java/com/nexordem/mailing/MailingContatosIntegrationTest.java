package com.nexordem.mailing;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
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
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MailingContatosIntegrationTest {

    private static final String SENHA = "Senha#Mailing1";
    private static final String GESTOR = "gestor.mailing@teste.local";
    private static final String MARKETING = "marketing.mailing@teste.local";
    private static final String API = "/api/v1/mailing";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcTemplate jdbc;

    private Unidade ceilandia;
    private Unidade sede;
    private String gestor;
    private String marketing;
    private String admin;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidade("Ceilândia");
        sede = unidade("OAB/DF - Sede");
        usuario(GESTOR, Perfil.GESTOR);
        usuario(MARKETING, Perfil.MARKETING);
        gestor = token(GESTOR);
        marketing = token(MARKETING);
        admin = JsonPath.read(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"admin@teste.local\",\"senha\":\"SenhaAdminTeste#1\"}")).andReturn()
                .getResponse().getContentAsString(), "$.accessToken");
    }

    @Test
    void categoriaUnicaPorContatoEmailUnicoPorUnidadeEExclusaoComDestino() throws Exception {
        String sufixo = sufixo();
        Long prev = categoria(gestor, ceilandia.getId(), "Previdenciário " + sufixo, "#1D4ED8");
        Long trab = categoria(gestor, ceilandia.getId(), "Trabalhista " + sufixo, null);
        // nome repetido (sem diferenciar acento/maiusculas) na mesma unidade
        enviar(post(API + "/categorias"), gestor,
                "{\"unidadeId\":%d,\"nome\":\"PREVIDENCIARIO %s\"}".formatted(ceilandia.getId(), sufixo))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("CATEGORIA_DUPLICADA")));

        String email = "maria." + sufixo + "@exemplo.com.br";
        Long maria = contato(gestor, ceilandia.getId(), prev, "Maria", "  " + email.toUpperCase() + " ");
        obter(API + "/contatos/" + maria, gestor).andExpect(jsonPath("$.email", is(email.toUpperCase())))
                .andExpect(jsonPath("$.categoriaId", is(prev.intValue())));

        // mesmo e-mail (outra caixa) na mesma unidade: recusado
        enviar(post(API + "/contatos"), gestor, contatoJson(ceilandia.getId(), trab, "Outra", email))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("CONTATO_DUPLICADO")));
        // sem categoria: recusado
        enviar(post(API + "/contatos"), gestor, contatoJson(ceilandia.getId(), null, "Sem cat", "sc" + sufixo + "@x.com"))
                .andExpect(status().isBadRequest());
        // categoria de outra unidade: recusado
        Long catSede = categoria(admin, sede.getId(), "Imprensa " + sufixo, null);
        enviar(post(API + "/contatos"), gestor, contatoJson(ceilandia.getId(), catSede, "X", "x" + sufixo + "@x.com"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("CATEGORIA_INVALIDA")));
        // o mesmo e-mail pode existir em outra unidade
        contato(admin, sede.getId(), catSede, "Maria", email);
        // gestor de Ceilandia nao enxerga a Sede
        obter(API + "/contatos?unidadeId=" + sede.getId(), gestor).andExpect(status().isForbidden());

        // trocar a categoria = mover o contato (continua com uma so)
        enviar(put(API + "/contatos/" + maria), gestor, contatoJson(ceilandia.getId(), trab, "Maria", email))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoriaId", is(trab.intValue())));
        obter(API + "/categorias?unidadeId=" + ceilandia.getId(), gestor).andExpect(status().isOk());

        // excluir categoria com contatos exige destino
        enviar(delete(API + "/categorias/" + trab), gestor, "").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("CATEGORIA_COM_CONTATOS")));
        enviar(delete(API + "/categorias/" + trab + "?moverPara=" + prev), gestor, "").andExpect(status().isNoContent());
        obter(API + "/contatos/" + maria, gestor).andExpect(jsonPath("$.categoriaId", is(prev.intValue())));

        // lote: mover e exportar
        Long joao = contato(gestor, ceilandia.getId(), prev, "João", "joao." + sufixo + "@x.com");
        Long fam = categoria(gestor, ceilandia.getId(), "Família " + sufixo, null);
        enviar(post(API + "/contatos/lote"), gestor,
                "{\"unidadeId\":%d,\"ids\":[%d,%d],\"acao\":\"MOVER\",\"categoriaId\":%d}".formatted(ceilandia.getId(),
                        maria, joao, fam)).andExpect(jsonPath("$.afetados", is(2)));
        byte[] xlsx = obter(API + "/contatos/exportar?unidadeId=" + ceilandia.getId() + "&categoriaId=" + fam, gestor)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(wb.getSheetAt(0).getLastRowNum()).isEqualTo(2);
        }
    }

    @Test
    void supressaoEReativacaoComNovoConsentimento() throws Exception {
        String sufixo = sufixo();
        Long cat = categoria(gestor, ceilandia.getId(), "Estudantes " + sufixo, null);
        String email = "bloq." + sufixo + "@x.com";
        String sup = enviar(post(API + "/supressao"), marketing,
                "{\"unidadeId\":%d,\"email\":\"%s\",\"motivo\":\"DESCADASTRO\"}".formatted(ceilandia.getId(), email))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long supId = ((Number) JsonPath.read(sup, "$.id")).longValue();
        Long id = contato(gestor, ceilandia.getId(), cat, "Bloqueado", email);
        obter(API + "/contatos/" + id, gestor).andExpect(jsonPath("$.status", is("DESCADASTRADO")))
                .andExpect(jsonPath("$.suprimido", is(true)));
        // reativar sem novo consentimento: recusado
        enviar(patch(API + "/contatos/" + id + "/status"), gestor, "{\"status\":\"ATIVO\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("CONSENTIMENTO_NECESSARIO")));
        enviar(patch(API + "/contatos/" + id + "/status"), gestor, "{\"status\":\"ATIVO\",\"novoConsentimento\":true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status", is("ATIVO")))
                .andExpect(jsonPath("$.baseLegalLgpd", is("CONSENTIMENTO")))
                .andExpect(jsonPath("$.suprimido", is(false)));
        // marketing nao remove da supressao
        String outro = enviar(post(API + "/supressao"), gestor,
                "{\"unidadeId\":%d,\"email\":\"o%s\"}".formatted(ceilandia.getId(), email)).andReturn().getResponse()
                .getContentAsString();
        Long outroId = ((Number) JsonPath.read(outro, "$.id")).longValue();
        enviar(delete(API + "/supressao/" + outroId), marketing, "").andExpect(status().isForbidden());
        enviar(delete(API + "/supressao/" + outroId), gestor, "").andExpect(status().isNoContent());
        assertThat(supId).isPositive();
    }

    @Test
    void importacaoCsvComErrosDuplicadosECategoriasNovas() throws Exception {
        String sufixo = sufixo();
        Long padrao = categoria(gestor, ceilandia.getId(), "Geral " + sufixo, null);
        Long existente = contato(gestor, ceilandia.getId(), padrao, "Já Existe", "ja." + sufixo + "@x.com");
        enviar(post(API + "/supressao"), gestor,
                "{\"unidadeId\":%d,\"email\":\"sup.%s@x.com\",\"motivo\":\"BOUNCE\"}".formatted(ceilandia.getId(), sufixo))
                .andExpect(status().isCreated());
        String csv = """
                Nome;E-mail;Área;Área de atuação
                Ana;ana.%1$s@x.com;Família %1$s;Divórcio
                Bruno;bruno.%1$s@x.com;;
                Errado;nao-e-email;;
                Ana de novo;ANA.%1$s@x.com;;
                Ja;ja.%1$s@x.com;Família %1$s;
                Sup;sup.%1$s@x.com;;
                """.formatted(sufixo);
        String up = mvc.perform(multipart(API + "/contatos/importacoes").file(new MockMultipartFile("arquivo",
                "contatos.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8))).param("unidadeId",
                        ceilandia.getId().toString()).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.totalLinhas", is(6)))
                .andExpect(jsonPath("$.sugestao.email", is(1))).andExpect(jsonPath("$.sugestao.nome", is(0)))
                .andExpect(jsonPath("$.sugestao.categoria", is(2))).andReturn().getResponse().getContentAsString();
        Long imp = ((Number) JsonPath.read(up, "$.id")).longValue();
        String cfg = """
                {"mapeamento":{"nome":0,"email":1,"categoria":2},"extras":{"3":""},"categoriaId":%d,
                 "criarCategorias":true,"acaoDuplicado":"ATUALIZAR","baseLegalLgpd":"LEGITIMO_INTERESSE"}"""
                .formatted(padrao);
        enviar(post(API + "/contatos/importacoes/" + imp + "/previa"), gestor, cfg).andExpect(status().isOk())
                .andExpect(jsonPath("$.total", is(6))).andExpect(jsonPath("$.novos", is(2)))
                .andExpect(jsonPath("$.atualizar", is(1))).andExpect(jsonPath("$.ignorados", is(2)))
                .andExpect(jsonPath("$.erros", is(1))).andExpect(jsonPath("$.categoriasNovas[0]", is("Família " + sufixo)))
                .andExpect(jsonPath("$.linhas[2].situacao", is("ERRO")))
                .andExpect(jsonPath("$.linhas[3].mensagem", is("E-mail repetido na planilha (linha 2)")));
        enviar(post(API + "/contatos/importacoes/" + imp + "/confirmar"), gestor, cfg).andExpect(status().isOk())
                .andExpect(jsonPath("$.novos", is(2)));
        // confirmar de novo: recusado
        enviar(post(API + "/contatos/importacoes/" + imp + "/confirmar"), gestor, cfg)
                .andExpect(status().isUnprocessableEntity());
        String ana = obter(API + "/contatos?unidadeId=" + ceilandia.getId() + "&termo=ana." + sufixo, gestor)
                .andExpect(jsonPath("$.content.length()", is(1))).andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(ana, "$.content[0].categoriaNome")).isEqualTo("Família " + sufixo);
        assertThat((String) JsonPath.read(ana, "$.content[0].camposExtras.areaDeAtuacao")).isEqualTo("Divórcio");
        assertThat((String) JsonPath.read(ana, "$.content[0].origem")).isEqualTo("IMPORTACAO");
        obter(API + "/contatos/" + existente, gestor).andExpect(jsonPath("$.categoriaNome", is("Família " + sufixo)));
        byte[] rel = obter(API + "/contatos/importacoes/" + imp + "/relatorio", gestor).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(rel))) {
            assertThat(wb.getSheet("Linhas").getLastRowNum()).isEqualTo(6);
        }
    }

    @Test
    void importacaoXlsxIgnorandoDuplicados() throws Exception {
        String sufixo = sufixo();
        Long cat = categoria(gestor, ceilandia.getId(), "Imprensa " + sufixo, null);
        contato(gestor, ceilandia.getId(), cat, "Dup", "dup." + sufixo + "@x.com");
        byte[] bytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            var s = wb.createSheet();
            String[][] dados = { { "Email", "Nome" }, { "novo." + sufixo + "@x.com", "Novo" },
                    { "dup." + sufixo + "@x.com", "Dup" } };
            for (int i = 0; i < dados.length; i++) {
                var r = s.createRow(i);
                r.createCell(0).setCellValue(dados[i][0]);
                r.createCell(1).setCellValue(dados[i][1]);
            }
            wb.write(out);
            bytes = out.toByteArray();
        }
        String up = mvc.perform(multipart(API + "/contatos/importacoes").file(new MockMultipartFile("arquivo",
                "c.xlsx", "application/octet-stream", bytes)).param("unidadeId", ceilandia.getId().toString())
                .header("Authorization", "Bearer " + marketing)).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        Long imp = ((Number) JsonPath.read(up, "$.id")).longValue();
        String cfg = """
                {"mapeamento":{"email":0,"nome":1},"categoriaId":%d,"acaoDuplicado":"IGNORAR",
                 "baseLegalLgpd":"CONSENTIMENTO"}""".formatted(cat);
        enviar(post(API + "/contatos/importacoes/" + imp + "/confirmar"), marketing, cfg).andExpect(status().isOk())
                .andExpect(jsonPath("$.novos", is(1))).andExpect(jsonPath("$.ignorados", is(1)));
        obter(API + "/contatos?unidadeId=" + ceilandia.getId() + "&termo=novo." + sufixo, marketing)
                .andExpect(jsonPath("$.content[0].consentimentoEm").isNotEmpty());
    }

    @Test
    void importacaoDePessoasDaComissaoMantemVinculo() throws Exception {
        String sufixo = sufixo();
        Long comissao = jdbc.queryForObject("""
                insert into comissao (unidade_id, nome, nome_normalizado) values (?, ?, ?) returning id""", Long.class,
                ceilandia.getId(), "Comissão Mailing " + sufixo, "comissao mailing " + sufixo);
        Long comEmail = pessoa("Pessoa Com Email " + sufixo, "pessoa." + sufixo + "@x.com", comissao);
        pessoa("Pessoa Sem Email " + sufixo, null, comissao);
        Long cat = categoria(gestor, ceilandia.getId(), "Comissionados " + sufixo, null);
        String body = """
                {"unidadeId":%d,"categoriaId":%d,"comissaoIds":[%d],"acaoDuplicado":"ATUALIZAR",
                 "baseLegalLgpd":"LEGITIMO_INTERESSE"}""".formatted(ceilandia.getId(), cat, comissao);
        obter(API + "/contatos/importar-pessoas/opcoes?unidadeId=" + ceilandia.getId(), marketing)
                .andExpect(status().isOk()).andExpect(jsonPath("$.comissoes[*].id", hasItem(comissao.intValue())));
        enviar(post(API + "/contatos/importar-pessoas/previa"), gestor, body).andExpect(jsonPath("$.encontradas", is(2)))
                .andExpect(jsonPath("$.semEmail", is(1))).andExpect(jsonPath("$.novos", is(1)));
        enviar(post(API + "/contatos/importar-pessoas"), gestor, body).andExpect(jsonPath("$.novos", is(1)));
        enviar(post(API + "/contatos/importar-pessoas"), gestor, body).andExpect(jsonPath("$.novos", is(0)))
                .andExpect(jsonPath("$.atualizados", is(1)));
        obter(API + "/contatos?unidadeId=" + ceilandia.getId() + "&categoriaId=" + cat, gestor)
                .andExpect(jsonPath("$.content.length()", is(1)))
                .andExpect(jsonPath("$.content[0].pessoaId", is(comEmail.intValue())))
                .andExpect(jsonPath("$.content[0].origem", is("PESSOAS")));
    }

    @Test
    void perfilMarketingSoAcessaOMailing() throws Exception {
        obter(API + "/categorias?unidadeId=" + ceilandia.getId(), marketing).andExpect(status().isOk());
        obter("/api/v1/unidades", marketing).andExpect(status().isOk());
        obter("/api/v1/pessoas", marketing).andExpect(status().isForbidden());
        obter("/api/v1/eventos", marketing).andExpect(status().isForbidden());
        enviar(post("/api/v1/unidades"), marketing, "{}").andExpect(status().isForbidden());
        obter(API + "/categorias?unidadeId=" + sede.getId(), marketing).andExpect(status().isForbidden());
        obter(API + "/categorias?unidadeId=" + ceilandia.getId(), "token-invalido").andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------

    private Long pessoa(String nome, String email, Long comissao) {
        Long id = jdbc.queryForObject("""
                insert into pessoa (nome_completo, oab_numero, email, tipo, empresa_id) values (?, ?, ?, 'ADVOGADO', 1) returning id""",
                Long.class, nome, String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits()) % 10_000_000),
                email);
        jdbc.update("""
                insert into vinculo_comissao (pessoa_id, comissao_id, cargo, status, origem)
                values (?, ?, 'MEMBRO', 'APROVADO', 'MANUAL')""", id, comissao);
        return id;
    }

    private Long categoria(String token, Long unidade, String nome, String cor) throws Exception {
        String json = enviar(post(API + "/categorias"), token, "{\"unidadeId\":%d,\"nome\":\"%s\"%s}".formatted(unidade,
                nome, cor == null ? "" : ",\"cor\":\"" + cor + "\"")).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private Long contato(String token, Long unidade, Long categoria, String nome, String email) throws Exception {
        String json = enviar(post(API + "/contatos"), token, contatoJson(unidade, categoria, nome, email))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private static String contatoJson(Long unidade, Long categoria, String nome, String email) {
        return """
                {"unidadeId":%d,"categoriaId":%s,"nome":"%s","email":"%s","baseLegalLgpd":"LEGITIMO_INTERESSE",
                 "camposExtras":{"oab":"123"}}""".formatted(unidade, categoria, nome, email);
    }

    private static String sufixo() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private Unidade unidade(String nome) {
        return unidadeRepository.findAll().stream().filter(u -> u.getNome().equals(nome)).findFirst().orElseThrow();
    }

    private void usuario(String email, Perfil perfil) {
        if (!usuarioRepository.existsByEmailIgnoreCase(email)) {
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome(email);
            u.setEmail(email);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(perfil);
            u.setUnidades(Set.of(ceilandia));
            usuarioRepository.save(u);
        }
    }

    private String token(String email) throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + SENHA + "\"}")).andExpect(status().isOk())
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
