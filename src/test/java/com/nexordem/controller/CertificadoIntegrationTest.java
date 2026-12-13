package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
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

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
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
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.repository.EventoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.service.FilaEmailService;

import jakarta.mail.internet.MimeMessage;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "api.arquivos.diretorio=target/arquivos-teste" })
class CertificadoIntegrationTest {

    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR = "gestor.certificado@teste.local";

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
    private FilaEmailService fila;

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
            u.setNome("Gestor certificado");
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
    void emissaoValidacaoReemissaoRevogacaoDownloadEEmail() throws Exception {
        Long ev = evento();
        LocalDateTime d = LocalDateTime.now().plusDays(10).withHour(9).withMinute(0).withSecond(0).withNano(0);
        Long manha = sessao(ev, "Abertura e palestra", d, d.plusHours(2));
        Long tarde = sessao(ev, "Oficina", d.plusHours(4), d.plusHours(5));
        String slug = slug(ev);
        String cpfAna = InscricaoEventoIntegrationTest.cpf();
        String ana = inscrever(slug, "Ana Certificada", cpfAna);
        String bruno = inscrever(slug, "Bruno Faltoso", InscricaoEventoIntegrationTest.cpf());
        Long idAna = inscricoes.findByCodigo(ana).orElseThrow().getId();
        Long idBruno = inscricoes.findByCodigo(bruno).orElseThrow().getId();
        lote(ev, manha, idAna);
        lote(ev, tarde, idAna, idBruno);
        Long palestrante = palestrante(ev, manha);

        // antes do inicio do evento nao emite
        obter(base(ev), gestor).andExpect(status().isOk()).andExpect(jsonPath("$.podeEmitir", is(false)));
        jaComecou(ev);

        enviar(put(base(ev) + "/configuracao"), gestor, """
                {"assinaturas":[{"nome":"Dra. Presidente","cargo":"Presidente da Subseção"}],
                 "incluirVerso":true,"cargaEquipe":"SESSAO_OU_EVENTO","emitirAoFinalizar":false}""")
                .andExpect(status().isOk()).andExpect(jsonPath("$.assinaturas", hasSize(1)))
                .andExpect(jsonPath("$.textoParticipante", notNullValue()));

        // previa com a configuracao do evento
        byte[] previa = enviar(post(base(ev) + "/pre-visualizar?tipo=PALESTRANTE"), gestor,
                "{\"cargaEquipe\":\"EVENTO\",\"incluirVerso\":false,\"emitirAoFinalizar\":false}").andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray();
        assertThat(texto(previa)).contains("Maria Aparecida Souza").contains("palestrante");

        String painel = obter(base(ev), gestor).andExpect(status().isOk())
                .andExpect(jsonPath("$.podeEmitir", is(true))).andExpect(jsonPath("$.participantes", hasSize(2)))
                .andExpect(jsonPath("$.equipe", hasSize(1)))
                .andExpect(jsonPath("$.equipe[0].cargaHoraria", is(120)))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Boolean>>read(painel, "$.participantes[?(@.nome == 'Ana Certificada')].elegivel"))
                .containsExactly(true);
        assertThat(JsonPath.<List<Boolean>>read(painel, "$.participantes[?(@.nome == 'Bruno Faltoso')].elegivel"))
                .containsExactly(false);

        // lote em segundo plano: Ana e o palestrante (Bruno nao tem frequencia)
        String em = enviar(post(base(ev) + "/emissoes"), gestor, "{\"todosElegiveis\":true,\"enviarEmail\":true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.total", is(2))).andReturn().getResponse()
                .getContentAsString();
        Number emId = JsonPath.read(em, "$.id");
        String fim = aguardar(ev, emId.longValue());
        assertThat(JsonPath.<String>read(fim, "$.status")).isEqualTo("CONCLUIDA");
        assertThat(JsonPath.<Integer>read(fim, "$.emitidos")).isEqualTo(2);

        painel = obter(base(ev), gestor).andExpect(jsonPath("$.validos", is(2))).andReturn().getResponse()
                .getContentAsString();
        String codAna = JsonPath.<List<String>>read(painel,
                "$.participantes[?(@.nome == 'Ana Certificada')].certificado.codigo").get(0);
        Number certAna = JsonPath.<List<Number>>read(painel,
                "$.participantes[?(@.nome == 'Ana Certificada')].certificado.id").get(0);
        assertThat(codAna).matches("[2-9A-Z]{4}-[2-9A-Z]{4}-[2-9A-Z]{4}");

        // PDF: nome, codigo, assinatura e verso com a programacao
        byte[] pdf = obter(base(ev) + "/" + certAna + "/pdf", gestor).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray();
        try (var doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isEqualTo(2);
            String t = new PDFTextStripper().getText(doc);
            assertThat(t).contains("Ana Certificada").contains(codAna).contains("Dra. Presidente")
                    .contains("Oficina").contains("3 horas");
        }

        // validacao publica (sem CPF), aceita minusculas
        String val = mvc.perform(get("/api/v1/publico/certificados/validar/" + codAna.toLowerCase()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status", is("VALIDO")))
                .andExpect(jsonPath("$.nome", is("Ana Certificada")))
                .andExpect(jsonPath("$.unidade", is("Subseção de Ceilândia")))
                .andExpect(jsonPath("$.unidadeId", is(ceilandia.getId().intValue()))).andReturn().getResponse()
                .getContentAsString();
        assertThat(val).doesNotContain(cpfAna).doesNotContain(cpfAna.substring(3, 9));
        mvc.perform(get("/api/v1/publico/certificados/validar/AAAA-BBBB-CCCC")).andExpect(status().isNotFound());

        // participante baixa com codigo da inscricao + CPF
        String consulta = "{\"codigo\":\"" + ana + "\",\"cpf\":\"" + cpfAna + "\"}";
        mvc.perform(post("/api/v1/publico/inscricoes-evento/certificados").contentType(MediaType.APPLICATION_JSON)
                .content(consulta)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].codigo", is(codAna)));
        byte[] baixado = mvc.perform(post("/api/v1/publico/inscricoes-evento/certificados/" + codAna + "/pdf")
                .contentType(MediaType.APPLICATION_JSON).content(consulta)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray();
        assertThat(baixado).isEqualTo(pdf);
        mvc.perform(post("/api/v1/publico/inscricoes-evento/certificados").contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"" + ana + "\",\"cpf\":\"" + InscricaoEventoIntegrationTest.cpf() + "\"}"))
                .andExpect(status().isUnprocessableEntity());

        // e-mail com o PDF anexo
        fila.processarFila();
        MimeMessage m = Arrays.stream(smtp.getReceivedMessages()).filter(x -> {
            try {
                return x.getSubject().startsWith("Seu certificado")
                        && Arrays.toString(x.getAllRecipients()).contains(cpfAna);
            } catch (Exception e) {
                return false;
            }
        }).findFirst().orElseThrow(() -> new AssertionError("e-mail do certificado não chegou"));
        assertThat(GreenMailUtil.getWholeMessage(m)).contains("certificado-" + codAna + ".pdf").contains(codAna);
        obter(base(ev), gestor).andExpect(jsonPath(
                "$.participantes[?(@.nome == 'Ana Certificada')].certificado.enviadoPorEmailEm", hasSize(1)));
        String enviado = obter(base(ev), gestor).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Object>>read(enviado,
                "$.participantes[?(@.nome == 'Ana Certificada')].certificado.enviadoPorEmailEm").get(0)).isNotNull();

        // reemissao: nova versao, a antiga fica substituida
        String novo = enviar(post(base(ev) + "/" + certAna + "/reemitir"), gestor, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.versao", is(2))).andReturn().getResponse().getContentAsString();
        String codNovo = JsonPath.read(novo, "$.codigo");
        Number idNovo = JsonPath.read(novo, "$.id");
        mvc.perform(get("/api/v1/publico/certificados/validar/" + codAna))
                .andExpect(jsonPath("$.status", is("SUBSTITUIDO")));

        // revogacao exige motivo
        enviar(post(base(ev) + "/" + idNovo + "/revogar"), gestor, "{\"motivo\":\"\"}")
                .andExpect(status().isBadRequest());
        enviar(post(base(ev) + "/" + idNovo + "/revogar"), gestor, "{\"motivo\":\"Emitido por engano\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status", is("REVOGADO")));
        mvc.perform(get("/api/v1/publico/certificados/validar/" + codNovo))
                .andExpect(jsonPath("$.status", is("REVOGADO")))
                .andExpect(jsonPath("$.motivoRevogacao", is("Emitido por engano")));
        obter(base(ev), gestor).andExpect(jsonPath("$.revogados", is(1)));

        // emite de novo (individual): versao 3; Bruno nao tem direito
        enviar(post(base(ev) + "/emitir-um"), gestor, "{\"inscricaoId\":" + idAna + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.versao", is(3))).andExpect(jsonPath("$.status", is("VALIDO")));
        enviar(post(base(ev) + "/emitir-um"), gestor, "{\"inscricaoId\":" + idAna + "}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("CERTIFICADO_JA_EMITIDO")));
        enviar(post(base(ev) + "/emitir-um"), gestor, "{\"inscricaoId\":" + idBruno + "}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("CERTIFICADO_SEM_DIREITO")));
        // nada a emitir em lote
        enviar(post(base(ev) + "/emissoes"), gestor, "{\"todosElegiveis\":true,\"enviarEmail\":false}")
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("NADA_A_EMITIR")));

        // ZIP com os validos (Ana v3 e o palestrante)
        byte[] zip = obter(base(ev) + "/zip", gestor).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray();
        assertThat(new String(zip, 0, 2)).isEqualTo("PK");

        // envio manual dos ainda nao enviados (a v3 de Ana)
        enviar(post(base(ev) + "/enviar"), gestor, "{\"todosNaoEnviados\":true,\"certificadoIds\":null}").andExpect(status().isOk())
                .andExpect(jsonPath("$.enfileirados", is(1)));
        assertThat(palestrante).isNotNull();
    }

    @Test
    void emiteAoFinalizarQuandoConfigurado() throws Exception {
        Long ev = evento();
        String cpf = InscricaoEventoIntegrationTest.cpf();
        String codigo = inscrever(slug(ev), "Davi Automático", cpf);
        enviar(post("/api/v1/eventos/" + ev + "/presencas/checkin"), gestor, "{\"codigo\":\"" + codigo + "\"}")
                .andExpect(jsonPath("$.situacao", is("REGISTRADA")));
        jaComecou(ev);
        enviar(put(base(ev) + "/configuracao"), gestor,
                "{\"cargaEquipe\":\"EVENTO\",\"emitirAoFinalizar\":true,\"incluirVerso\":false}")
                .andExpect(status().isOk());
        obter(base(ev), gestor).andExpect(jsonPath("$.emissao", nullValue()));
        enviar(post("/api/v1/eventos/" + ev + "/finalizar"), gestor, "").andExpect(status().isOk());

        String painel = null;
        for (int i = 0; i < 150; i++) {
            painel = obter(base(ev), gestor).andReturn().getResponse().getContentAsString();
            Object emissao = JsonPath.read(painel, "$.emissao");
            if (emissao != null && !"PROCESSANDO".equals(JsonPath.read(painel, "$.emissao.status"))) {
                break;
            }
            Thread.sleep(200);
        }
        assertThat(JsonPath.<String>read(painel, "$.emissao.status")).isEqualTo("CONCLUIDA");
        assertThat(JsonPath.<Integer>read(painel, "$.validos")).isEqualTo(1);
        assertThat(JsonPath.<Boolean>read(painel, "$.emissao.enviarEmail")).isTrue();
    }

    @Test
    void foraDoEscopoEModelos() throws Exception {
        Long ev = evento();
        obter(base(ev), admin).andExpect(status().isOk());
        mvc.perform(get(base(ev))).andExpect(status().isUnauthorized());
        // modelos padrao do sistema aparecem para o gestor; previa gera PDF
        String modelos = obter("/api/v1/modelos-certificado", gestor).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(modelos, "$[*].nome")).contains("Clássico", "Moderno",
                "Institucional");
        Number id = JsonPath.<List<Number>>read(modelos, "$[?(@.nome == 'Moderno')].id").get(0);
        String modelo = obter("/api/v1/modelos-certificado/" + id, gestor).andReturn().getResponse()
                .getContentAsString();
        String corpo = """
                {"orientacao":"PAISAGEM","htmlConteudo":%s,"cssConteudo":%s,"versoHtml":null,"verso":false}"""
                .formatted(quote(JsonPath.read(modelo, "$.htmlConteudo")),
                        quote(JsonPath.read(modelo, "$.cssConteudo")));
        byte[] pdf = enviar(post("/api/v1/modelos-certificado/pre-visualizar"), gestor, corpo)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(texto(pdf)).contains("Maria Aparecida Souza");
        // modelo do sistema: gestor nao edita
        enviar(put("/api/v1/modelos-certificado/" + id), gestor, """
                {"nome":"X","orientacao":"PAISAGEM","htmlConteudo":"<p>x</p>","cssConteudo":"","ativo":true}""")
                .andExpect(status().isForbidden());
    }

    @Test
    void modeloComFundoEnviadoEditorVisual() throws Exception {
        // fundo em PDF de uma pagina
        byte[] fundoPdf;
        try (var d = new org.apache.pdfbox.pdmodel.PDDocument(); var out = new java.io.ByteArrayOutputStream()) {
            d.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            d.save(out);
            fundoPdf = out.toByteArray();
        }
        String fundo = mvc.perform(multipart("/api/v1/modelos-certificado/fundos")
                .file(new MockMultipartFile("arquivo", "meu-fundo.pdf", "application/pdf", fundoPdf))
                .header("Authorization", "Bearer " + gestor)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType", is("application/pdf"))).andReturn().getResponse()
                .getContentAsString();
        String fundoId = JsonPath.read(fundo, "$.id");
        // o editor recebe o PDF como imagem
        obter("/api/v1/modelos-certificado/fundos/" + fundoId, gestor).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType("image/png"));

        String campos = """
                [{"tipo":"TEXTO","conteudo":"{{participante.nome}}","x":10,"y":30,"largura":80,"altura":0,
                  "fonte":"SERIF","tamanho":30,"cor":"#112233","alinhamento":"CENTRO","negrito":true,"italico":false},
                 {"tipo":"TEXTO","conteudo":"{{certificado.texto}}","x":10,"y":45,"largura":80,"altura":0,
                  "fonte":"SANS","tamanho":14,"cor":"#000000","alinhamento":"CENTRO","negrito":false,"italico":false},
                 {"tipo":"QRCODE","conteudo":null,"x":85,"y":75,"largura":10,"altura":0,"fonte":null,"tamanho":0,
                  "cor":null,"alinhamento":null,"negrito":false,"italico":false}]""";
        byte[] previa = enviar(post("/api/v1/modelos-certificado/pre-visualizar"), gestor, """
                {"tipo":"IMAGEM_FUNDO","orientacao":"PAISAGEM","imagemFundoId":"%s","campos":%s,"verso":false}"""
                .formatted(fundoId, campos)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray();
        assertThat(texto(previa)).contains("Maria Aparecida Souza").contains("participou do evento");

        // campo fora da pagina e recusado
        enviar(post("/api/v1/modelos-certificado/pre-visualizar"), gestor, """
                {"tipo":"IMAGEM_FUNDO","orientacao":"PAISAGEM","imagemFundoId":"%s","campos":[{"tipo":"TEXTO",
                 "conteudo":"x","x":150,"y":0,"largura":10,"altura":0,"fonte":"SANS","tamanho":10,"cor":"#000000",
                 "alinhamento":"ESQUERDA","negrito":false,"italico":false}],"verso":false}""".formatted(fundoId))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("CAMPO_INVALIDO")));

        String modelo = enviar(post("/api/v1/modelos-certificado"), gestor, """
                {"unidadeId":%d,"nome":"Fundo da subseção","tipo":"IMAGEM_FUNDO","orientacao":"PAISAGEM",
                 "imagemFundoId":"%s","campos":%s,"ativo":true}""".formatted(ceilandia.getId(), fundoId, campos))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.campos", hasSize(3)))
                .andExpect(jsonPath("$.imagemFundoTipo", is("application/pdf"))).andReturn().getResponse()
                .getContentAsString();
        Number modeloId = JsonPath.read(modelo, "$.id");

        // usa no evento e emite
        Long ev = evento();
        String cpf = InscricaoEventoIntegrationTest.cpf();
        String codigo = inscrever(slug(ev), "Helena Fundo Enviado", cpf);
        enviar(post("/api/v1/eventos/" + ev + "/presencas/checkin"), gestor, "{\"codigo\":\"" + codigo + "\"}")
                .andExpect(jsonPath("$.situacao", is("REGISTRADA")));
        jaComecou(ev);
        enviar(put(base(ev) + "/configuracao"), gestor, """
                {"modeloParticipanteId":%d,"cargaEquipe":"EVENTO","emitirAoFinalizar":false,"incluirVerso":false}"""
                .formatted(modeloId.longValue())).andExpect(status().isOk());
        String c = enviar(post(base(ev) + "/emitir-um"), gestor,
                "{\"inscricaoId\":" + inscricoes.findByCodigo(codigo).orElseThrow().getId() + "}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Number certId = JsonPath.read(c, "$.id");
        byte[] pdf = obter(base(ev) + "/" + certId + "/pdf", gestor).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray();
        assertThat(texto(pdf)).contains("Helena Fundo Enviado").contains("participou do evento");
        // desativa para nao virar o modelo padrao de Ceilandia nos outros testes
        enviar(put("/api/v1/modelos-certificado/" + modeloId), gestor, """
                {"unidadeId":%d,"nome":"Fundo da subseção","tipo":"IMAGEM_FUNDO","orientacao":"PAISAGEM",
                 "imagemFundoId":"%s","campos":%s,"ativo":false}""".formatted(ceilandia.getId(), fundoId, campos))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ativo", is(false)));

        // fundo enviado por outra pessoa (e nao usado em modelo visivel) nao abre
        String fundo2 = mvc.perform(multipart("/api/v1/modelos-certificado/fundos")
                .file(new MockMultipartFile("arquivo", "x.pdf", "application/pdf", fundoPdf))
                .header("Authorization", "Bearer " + admin)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        obter("/api/v1/modelos-certificado/fundos/" + JsonPath.read(fundo2, "$.id"), gestor)
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
                .replace("\t", "\\t") + "\"";
    }

    private static String texto(byte[] pdf) throws Exception {
        try (var doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    private static String base(Long ev) {
        return "/api/v1/eventos/" + ev + "/certificados";
    }

    /** Coloca o inicio do evento no passado (os certificados so saem depois do inicio). */
    private void jaComecou(Long ev) {
        Evento e = eventos.findById(ev).orElseThrow();
        LocalDateTime inicio = LocalDateTime.now().minusDays(1);
        e.setDataFim(inicio.plusHours(6).plusDays(e.getDataFim().toLocalDate().toEpochDay()
                - e.getDataInicio().toLocalDate().toEpochDay()));
        e.setDataInicio(inicio);
        eventos.saveAndFlush(e);
    }

    private String aguardar(Long ev, long emissaoId) throws Exception {
        String r = null;
        for (int i = 0; i < 150; i++) {
            r = obter(base(ev) + "/emissoes/" + emissaoId, gestor).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString();
            if (!"PROCESSANDO".equals(JsonPath.read(r, "$.status"))) {
                return r;
            }
            Thread.sleep(200);
        }
        throw new AssertionError("Emissão não terminou: " + r);
    }

    private void lote(Long ev, Long sessao, Long... ids) throws Exception {
        enviar(post("/api/v1/eventos/" + ev + "/presencas/lote"), gestor,
                "{\"sessaoId\":%d,\"presente\":true,\"inscricaoIds\":%s}".formatted(sessao, List.of(ids)))
                .andExpect(status().isOk());
    }

    private Long palestrante(Long ev, Long sessao) throws Exception {
        String cpf = InscricaoEventoIntegrationTest.cpf();
        String pessoa = enviar(post("/api/v1/pessoas"), gestor, "{\"nomeCompleto\":\"Paula Palestrante\",\"cpf\":\""
                + cpf + "\",\"email\":\"" + cpf + "@teste.local\",\"tipo\":\"ADVOGADO\",\"oabNumero\":\""
                + cpf.substring(0, 6) + "\"}").andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        Number pessoaId = JsonPath.read(pessoa, "$.id");
        String r = enviar(post("/api/v1/eventos/" + ev + "/equipe"), gestor,
                "{\"pessoaId\":%d,\"funcao\":\"PALESTRANTE\",\"sessaoId\":%d}".formatted(pessoaId.longValue(), sessao))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    private Long evento() throws Exception {
        LocalDateTime inicio = LocalDateTime.now().plusDays(10).withHour(9).withMinute(0).withSecond(0).withNano(0);
        String titulo = "Evento certificado " + UUID.randomUUID().toString().substring(0, 8);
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

    private Long sessao(Long ev, String titulo, LocalDateTime inicio, LocalDateTime fim) throws Exception {
        String r = enviar(post("/api/v1/eventos/" + ev + "/sessoes"), gestor,
                "{\"titulo\":\"%s\",\"inicio\":\"%s\",\"fim\":\"%s\",\"cargaHoraria\":null}".formatted(titulo, inicio,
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
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status", is("CONFIRMADA"))).andReturn()
                .getResponse().getContentAsString();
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
