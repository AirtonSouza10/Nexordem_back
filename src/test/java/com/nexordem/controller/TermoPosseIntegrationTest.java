package com.nexordem.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.Unidade;
import com.nexordem.repository.CertificadoTemplateRepository;
import com.nexordem.repository.EventoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.UnidadeRepository;

/**
 * Termo de posse: um termo por pessoa e por comissao, sem exigir frequencia, liberado desde a publicacao, com a
 * comissao guardada no certificado, validacao publica propria e revogacao dos termos de quem faltou.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "api.arquivos.diretorio=target/arquivos-teste" })
class TermoPosseIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UnidadeRepository unidades;
    @Autowired
    private EventoRepository eventos;
    @Autowired
    private InscricaoEventoRepository inscricoes;
    @Autowired
    private CertificadoTemplateRepository templates;
    @Autowired
    private com.nexordem.repository.EmpresaRepository empresas;
    @Autowired
    private com.nexordem.repository.UsuarioRepository usuarios;
    @Autowired
    private org.springframework.security.crypto.password.PasswordEncoder encoder;
    @Autowired
    private com.nexordem.hub.CadastrosPadraoEmpresa cadastrosPadrao;
    @Autowired
    private com.nexordem.repository.EmpresaSistemaRepository liberacoes;

    private Unidade ceilandia;
    private String admin;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidades.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        admin = token("admin@teste.local", "SenhaAdminTeste#1");
    }

    @Test
    void umTermoPorComissaoSemFrequenciaComValidacaoERevogacaoDosAusentes() throws Exception {
        String sufixo = UUID.randomUUID().toString().substring(0, 6);
        Long criancas = comissao("Comissão da Criança e Adolescente " + sufixo);
        Long idoso = comissao("Comissão do Idoso " + sufixo);
        Long ana = pessoa("Ana Carolina Costa Ferreira " + sufixo);
        Long beto = pessoa("Beto Ausente " + sufixo);
        vincular(criancas, ana, "PRESIDENTE");
        vincular(idoso, ana, "MEMBRO");
        vincular(criancas, beto, "MEMBRO");

        Long ev = evento();
        LocalDateTime inicio = eventos.findById(ev).orElseThrow().getDataInicio();
        Long sessao = sessao(ev, inicio, inicio.plusHours(2));
        configurarTermo(ev, "para o biênio 2027/2028");

        // lote por comissao: Ana e Beto entram com a comissao; o lote da segunda comissao acrescenta a de Ana
        lote(ev, criancas).andExpect(jsonPath("$.criadas", is(2)));
        lote(ev, idoso).andExpect(jsonPath("$.criadas", is(0))).andExpect(jsonPath("$.jaInscritas", is(1)));
        // Carla se inscreve pelo formulario publico: fica pendente ate escolherem a comissao
        String carla = inscreverPublico(ev, "Carla Sem Comissão " + sufixo);
        Long idCarla = inscricoes.findByCodigo(carla).orElseThrow().getId();

        // antes do inicio do evento ja pode emitir (os termos sao impressos antes), sem exigir frequencia (75%)
        String painel = obter(base(ev)).andExpect(status().isOk()).andExpect(jsonPath("$.podeEmitir", is(true)))
                .andExpect(jsonPath("$.termoPosse", is(true))).andExpect(jsonPath("$.participantes", hasSize(4)))
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> linhas = JsonPath.read(painel, "$.participantes");
        Map<String, Object> pendente = linhas.stream().filter(l -> l.get("inscricaoId").equals(idCarla.intValue()))
                .findFirst().orElseThrow();
        assertThat(pendente.get("elegivel")).isEqualTo(false);
        assertThat(pendente.get("pendencia")).isEqualTo("ESCOLHER_COMISSAO");
        assertThat(linhas.stream().filter(l -> Boolean.TRUE.equals(l.get("elegivel")))).hasSize(3);

        // emite todos: os tres termos (Ana em duas comissoes), sem e-mail
        String em = enviar(post(base(ev) + "/emissoes"), "{\"todosElegiveis\":true,\"enviarEmail\":false}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String fim = aguardar(ev, ((Number) JsonPath.read(em, "$.id")).longValue());
        assertThat((Integer) JsonPath.read(fim, "$.emitidos")).isEqualTo(3);

        painel = obter(base(ev)).andReturn().getResponse().getContentAsString();
        List<String> codigos = JsonPath.read(painel, "$.participantes[?(@.comissaoPosse == 'Comissão da Criança e Adolescente "
                + sufixo + "' && @.nome =~ /Ana.*/)].certificado.codigo");
        String codigoAna = codigos.get(0);

        // validacao publica: "Termo de posse", com a comissao e sem carga horaria
        mvc.perform(get("/api/v1/publico/certificados/validar/" + codigoAna)).andExpect(status().isOk())
                .andExpect(jsonPath("$.documento", is("Termo de posse")))
                .andExpect(jsonPath("$.tipo", is("Termo de posse")))
                .andExpect(jsonPath("$.comissao", is("Comissão da Criança e Adolescente " + sufixo)))
                .andExpect(jsonPath("$.cargaHoraria", nullValue()));

        // o PDF tem o texto de ata, a comissao em maiusculas e o mandato do evento
        Number certId = JsonPath.<List<Number>>read(painel, "$.participantes[?(@.certificado.codigo == '" + codigoAna
                + "')].certificado.id").get(0);
        byte[] pdf = mvc.perform(get(base(ev) + "/" + certId + "/pdf").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        String texto = texto(pdf).replaceAll("\\s+", " ");
        assertThat(texto).contains("TERMO DE POSSE", "Ana Carolina Costa Ferreira " + sufixo,
                ("COMISSÃO DA CRIANÇA E ADOLESCENTE " + sufixo).toUpperCase(), "para o biênio 2027/2028",
                "SUBSEÇÃO DE CEILÂNDIA");
        assertThat(texto).containsPattern("Aos? .* do mês de .* do ano de dois mil e");

        // a troca da comissao depois nao altera o termo emitido
        enviar(put("/api/v1/comissoes/" + criancas), "{\"nome\":\"Comissão Renomeada " + sufixo + "\"}")
                .andExpect(status().isOk());
        Long idAna = inscricoes.findByEventoIdAndPessoaId(ev, ana).orElseThrow().getId();
        mvc.perform(delete("/api/v1/eventos/" + ev + "/inscricoes/" + idAna + "/comissoes-posse/" + criancas)
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.selecionadas", hasSize(1)));
        mvc.perform(get("/api/v1/publico/certificados/validar/" + codigoAna)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("VALIDO")))
                .andExpect(jsonPath("$.comissao", is("Comissão da Criança e Adolescente " + sufixo)));

        // ficha da inscricao: escolhe a comissao de Carla (as opcoes sao as da unidade) e emite so o termo dela
        obter("/api/v1/eventos/" + ev + "/inscricoes/" + idCarla + "/comissoes-posse").andExpect(status().isOk())
                .andExpect(jsonPath("$.selecionadas", hasSize(0)))
                .andExpect(jsonPath("$.opcoes[*].comissaoId", hasItem(idoso.intValue())));
        enviar(post("/api/v1/eventos/" + ev + "/inscricoes/" + idCarla + "/comissoes-posse"),
                "{\"comissaoId\":" + idoso + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.selecionadas[0].comissaoId", is(idoso.intValue())));
        enviar(post(base(ev) + "/emitir-um"), "{\"inscricaoId\":" + idCarla + "}").andExpect(status().isOk());
        enviar(post(base(ev) + "/emitir-um"), "{\"inscricaoId\":" + idCarla + ",\"comissaoId\":" + idoso + "}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("CERTIFICADO_JA_EMITIDO")));

        // revogar os termos de quem faltou: so depois da posse
        enviar(post(base(ev) + "/revogar-ausentes"), "").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("POSSE_NAO_ACONTECEU")));
        jaComecou(ev);
        enviar(post("/api/v1/eventos/" + ev + "/presencas/lote"),
                "{\"sessaoId\":%d,\"presente\":true,\"inscricaoIds\":[%d]}".formatted(sessao, idAna))
                .andExpect(status().isOk());
        enviar(post(base(ev) + "/revogar-ausentes"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.revogados", is(2))).andExpect(jsonPath("$.mantidos", is(2)));
        painel = obter(base(ev)).andReturn().getResponse().getContentAsString();
        List<String> motivos = JsonPath.read(painel, "$.participantes[?(@.certificado.status == 'REVOGADO')]"
                + ".certificado.motivoRevogacao");
        assertThat(motivos).hasSize(2).containsOnly("Não compareceu à posse");
        mvc.perform(get("/api/v1/publico/certificados/validar/" + codigoAna)).andExpect(jsonPath("$.status",
                is("VALIDO")));
    }

    @Test
    void comissaoDeOutraUnidadeOuInexistenteNaoEntraNaInscricao() throws Exception {
        Long ev = evento();
        configurarTermo(ev, null);
        String codigo = inscreverPublico(ev, "Dora " + UUID.randomUUID().toString().substring(0, 6));
        Long id = inscricoes.findByCodigo(codigo).orElseThrow().getId();
        Unidade outra = unidades.findAll().stream()
                .filter(u -> !u.getId().equals(ceilandia.getId()) && u.getEmpresa().getId().equals(1L)).findFirst()
                .orElseThrow();
        Long deOutra = ((Number) JsonPath.read(enviar(post("/api/v1/unidades/" + outra.getId() + "/comissoes"),
                "{\"nome\":\"Comissão de outra unidade " + UUID.randomUUID().toString().substring(0, 6) + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        enviar(post("/api/v1/eventos/" + ev + "/inscricoes/" + id + "/comissoes-posse"), "{\"comissaoId\":" + deOutra + "}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo", is("COMISSAO_INVALIDA")));
        enviar(post("/api/v1/eventos/" + ev + "/inscricoes/" + id + "/comissoes-posse"), "{\"comissaoId\":999999}")
                .andExpect(status().isNotFound());
        obter("/api/v1/eventos/" + ev + "/inscricoes/" + id + "/comissoes-posse")
                .andExpect(jsonPath("$.opcoes[*].comissaoId", not(hasItem(deOutra.intValue()))));
    }

    @Test
    void certificadosComunsContinuamExigindoFrequenciaEOInicio() throws Exception {
        Long ev = evento();
        inscreverPublico(ev, "Elisa Comum " + UUID.randomUUID().toString().substring(0, 6));
        obter(base(ev)).andExpect(jsonPath("$.podeEmitir", is(false))).andExpect(jsonPath("$.termoPosse", is(false)));
        jaComecou(ev);
        obter(base(ev)).andExpect(jsonPath("$.podeEmitir", is(true)))
                .andExpect(jsonPath("$.participantes[0].elegivel", is(false)))
                .andExpect(jsonPath("$.participantes[0].comissaoPosse", nullValue()));
    }

    @Test
    void empresaNaoVeNemUsaOTermoNemAsComissoesDeOutraEmpresa() throws Exception {
        Unidade sedeB = empresaB();
        String b = token("admin.b@empresa-b.local", "SenhaEmpresaB#1");
        Long termo = templates.findByChave("termo-posse").orElseThrow().getId();

        // B ve o termo de fabrica e faz a copia dela
        mvc.perform(get("/api/v1/certificados/templates/" + termo).header("Authorization", "Bearer " + b))
                .andExpect(status().isOk());
        String copia = mvc.perform(post("/api/v1/certificados/templates/" + termo + "/duplicar")
                .header("Authorization", "Bearer " + b).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Termo de posse da B\",\"unidadeId\":" + sedeB.getId() + "}"))
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
        Long copiaB = ((Number) JsonPath.read(copia, "$.id")).longValue();
        Long comissaoB = ((Number) JsonPath.read(mvc.perform(post("/api/v1/unidades/" + sedeB.getId() + "/comissoes")
                .header("Authorization", "Bearer " + b).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Comissão da B " + UUID.randomUUID().toString().substring(0, 6) + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();

        // A nao ve a copia de B nem consegue usa-la no evento
        obter("/api/v1/certificados/templates/" + copiaB).andExpect(status().isNotFound());
        Long ev = evento();
        enviar(put(base(ev) + "/configuracao"), """
                {"incluirVerso":false,"cargaEquipe":"SESSAO_OU_EVENTO","emitirAoFinalizar":false,
                 "templateParticipanteId":%d}""".formatted(copiaB)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo", is("TEMPLATE_INVALIDO")));

        // a inscricao e o lote nao aceitam a comissao de B (404, como o resto do hub), nem a listam
        configurarTermo(ev, null);
        String codigo = inscreverPublico(ev, "Fabio " + UUID.randomUUID().toString().substring(0, 6));
        Long id = inscricoes.findByCodigo(codigo).orElseThrow().getId();
        enviar(post("/api/v1/eventos/" + ev + "/inscricoes/" + id + "/comissoes-posse"),
                "{\"comissaoId\":" + comissaoB + "}").andExpect(status().isNotFound());
        enviar(post("/api/v1/eventos/" + ev + "/inscricoes/lote-comissao"),
                "{\"comissaoId\":%d,\"categoriaId\":%d}".formatted(comissaoB, categoria()))
                .andExpect(status().isNotFound());
        obter("/api/v1/eventos/" + ev + "/inscricoes/" + id + "/comissoes-posse").andExpect(status().isOk())
                .andExpect(jsonPath("$.opcoes[*].comissaoId", not(hasItem(comissaoB.intValue()))));
        // e B nao enxerga a inscricao do evento de A (mesma resposta das outras telas do evento)
        int ficha = mvc.perform(get("/api/v1/eventos/" + ev + "/inscricoes/" + id).header("Authorization", "Bearer " + b))
                .andReturn().getResponse().getStatus();
        assertThat(ficha).isIn(403, 404);
        mvc.perform(get("/api/v1/eventos/" + ev + "/inscricoes/" + id + "/comissoes-posse")
                .header("Authorization", "Bearer " + b)).andExpect(status().is(ficha));
    }

    private Unidade empresaB() {
        com.nexordem.entidade.Empresa b = empresas.findBySlug("empresa-b").orElseGet(() -> {
            com.nexordem.entidade.Empresa e = new com.nexordem.entidade.Empresa();
            e.setNome("Empresa B Ltda");
            e.setNomeExibicao("Empresa B");
            e.setSlug("empresa-b");
            return empresas.save(e);
        });
        cadastrosPadrao.criar(b.getId());
        com.nexordem.EmpresasTeste.liberarSistemaAtual(liberacoes, b);
        Unidade sede = unidades.findAll().stream().filter(u -> u.getEmpresa().getId().equals(b.getId())).findFirst()
                .orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setEmpresa(b);
                    u.setNome("OAB/DF - Sede");
                    u.setTipo(com.nexordem.enumerator.TipoUnidade.SEDE);
                    u.setUf("SP");
                    return unidades.save(u);
                });
        if (!usuarios.existsByEmailIgnoreCase("admin.b@empresa-b.local")) {
            com.nexordem.entidade.Usuario u = new com.nexordem.entidade.Usuario();
            u.setEmpresa(b);
            u.setNome("admin.b@empresa-b.local");
            u.setEmail("admin.b@empresa-b.local");
            u.setSenhaHash(encoder.encode("SenhaEmpresaB#1"));
            u.setPerfil(com.nexordem.enumerator.Perfil.SUPER_ADMIN);
            u.setUnidades(java.util.Set.of());
            usuarios.save(u);
        }
        return sede;
    }

    // ------------------------------------------------------------------

    private void configurarTermo(Long ev, String mandato) throws Exception {
        Long termo = templates.findByChave("termo-posse").orElseThrow().getId();
        enviar(put(base(ev) + "/configuracao"), """
                {"assinaturas":[{"nome":"Ana Carla Paz Ribeiro","cargo":"Presidente Subseção de Ceilândia"}],
                 "incluirVerso":false,"cargaEquipe":"SESSAO_OU_EVENTO","emitirAoFinalizar":false,
                 "templateParticipanteId":%d,"posseMandato":%s}""".formatted(termo,
                mandato == null ? "null" : "\"" + mandato + "\""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.templateParticipanteId", is(termo.intValue())));
    }

    private ResultActions lote(Long ev, Long comissao) throws Exception {
        return enviar(post("/api/v1/eventos/" + ev + "/inscricoes/lote-comissao"),
                "{\"comissaoId\":%d,\"categoriaId\":%d}".formatted(comissao, categoria())).andExpect(status().isOk());
    }

    private long categoria() throws Exception {
        String categorias = obter("/api/v1/categorias-participante").andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(categorias, "$[?(@.codigo == 'PUBLICO_GERAL')].id");
        return ids.get(0).longValue();
    }

    private Long comissao(String nome) throws Exception {
        return id(enviar(post("/api/v1/unidades/" + ceilandia.getId() + "/comissoes"), "{\"nome\":\"" + nome + "\"}")
                .andExpect(status().isCreated()));
    }

    private Long pessoa(String nome) throws Exception {
        String cpf = InscricaoEventoIntegrationTest.cpf();
        return id(enviar(post("/api/v1/pessoas"), "{\"nomeCompleto\":\"" + nome + "\",\"cpf\":\"" + cpf
                + "\",\"email\":\"" + cpf + "@teste.local\",\"tipo\":\"ADVOGADO\",\"oabNumero\":\"" + cpf.substring(0, 6)
                + "\"}").andExpect(status().isCreated()));
    }

    private void vincular(Long comissao, Long pessoa, String cargo) throws Exception {
        enviar(post("/api/v1/comissoes/" + comissao + "/vinculos"),
                "{\"pessoaId\":" + pessoa + ",\"cargo\":\"" + cargo + "\"}").andExpect(status().isCreated());
    }

    private Long evento() throws Exception {
        LocalDateTime inicio = LocalDateTime.now().plusDays(10).withHour(9).withMinute(0).withSecond(0).withNano(0);
        String json = """
                {"unidadeId":%d,"titulo":"Posse das comissões %s","tipo":"CURSO","modalidade":"PRESENCIAL",
                 "dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,"local":"Auditório",
                 "permiteListaEspera":false,"gratuito":true,"valorBase":null,
                 "horasLimiteCancelamento":24,"frequenciaMinimaCertificado":75,"publico":true}"""
                .formatted(ceilandia.getId(), UUID.randomUUID().toString().substring(0, 8), inicio, inicio.plusHours(3));
        Long id = id(enviar(post("/api/v1/eventos"), json).andExpect(status().isCreated()));
        enviar(post("/api/v1/eventos/" + id + "/publicar"), "").andExpect(status().isOk());
        return id;
    }

    private Long sessao(Long ev, LocalDateTime inicio, LocalDateTime fim) throws Exception {
        return id(enviar(post("/api/v1/eventos/" + ev + "/sessoes"),
                "{\"titulo\":\"Cerimônia de posse\",\"inicio\":\"%s\",\"fim\":\"%s\",\"cargaHoraria\":null}"
                        .formatted(inicio, fim)).andExpect(status().isCreated()));
    }

    private String inscreverPublico(Long ev, String nome) throws Exception {
        String slug = JsonPath.read(obter("/api/v1/eventos/" + ev).andReturn().getResponse().getContentAsString(),
                "$.slug");
        String cpf = InscricaoEventoIntegrationTest.cpf();
        String dados = """
                {"participante":{"nomeCompleto":"%s","cpf":"%s","email":"%s@teste.local"},
                 "categoriaId":%d,"aceiteLgpd":true}""".formatted(nome, cpf, cpf, categoria());
        String r = mvc.perform(multipart("/api/v1/publico/eventos/" + slug + "/inscricoes")
                .file(new MockMultipartFile("dados", "", "application/json", dados.getBytes())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(r, "$.codigo");
    }

    private void jaComecou(Long ev) {
        Evento e = eventos.findById(ev).orElseThrow();
        LocalDateTime inicio = LocalDateTime.now().minusHours(2);
        e.setDataInicio(inicio);
        e.setDataFim(inicio.plusHours(3));
        eventos.saveAndFlush(e);
    }

    private String aguardar(Long ev, long emissaoId) throws Exception {
        String r = null;
        for (int i = 0; i < 200; i++) {
            r = obter(base(ev) + "/emissoes/" + emissaoId).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString();
            if (!"PROCESSANDO".equals(JsonPath.read(r, "$.status"))) {
                return r;
            }
            Thread.sleep(200);
        }
        throw new AssertionError("Emissão não terminou: " + r);
    }

    private static String base(Long ev) {
        return "/api/v1/eventos/" + ev + "/certificados";
    }

    private static String texto(byte[] pdf) throws Exception {
        try (var doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    private static Long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private String token(String email, String senha) throws Exception {
        String json = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }

    private ResultActions enviar(MockHttpServletRequestBuilder req, String json) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions obter(String url) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + admin));
    }
}
