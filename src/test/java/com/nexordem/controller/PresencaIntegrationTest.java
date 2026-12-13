package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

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
import com.nexordem.enumerator.Perfil;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "api.arquivos.diretorio=target/arquivos-teste" })
class PresencaIntegrationTest {

    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR = "gestor.presenca@teste.local";
    private static final AtomicInteger SEQ = new AtomicInteger(800_000);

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
            u.setNome("Gestor presença");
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
    void checkinPorSessaoLoteFrequenciaEListaPdf() throws Exception {
        Long ev = evento();
        LocalDateTime d = LocalDateTime.now().plusDays(10).withHour(9).withMinute(0).withSecond(0).withNano(0);
        Long s1 = sessao(ev, "Manhã", d, d.plusHours(2));
        Long s2 = sessao(ev, "Tarde", d.plusHours(4), d.plusHours(5));
        String slug = slug(ev);
        String ana = inscrever(slug, "Ana Presença");
        String bruno = inscrever(slug, "Bruno Presença");
        String carla = inscrever(slug, "Carla Cancelada");
        Long idAna = id(ana);
        Long idBruno = id(bruno);
        Long idCarla = id(carla);
        enviar(post(base(ev) + "/inscricoes/" + idCarla + "/cancelar"), gestor, "{\"motivo\":\"desistiu\"}")
                .andExpect(status().isOk());

        obter(base(ev) + "/presencas/painel", gestor).andExpect(status().isOk())
                .andExpect(jsonPath("$.sessoes", hasSize(2))).andExpect(jsonPath("$.confirmadas", is(2)))
                .andExpect(jsonPath("$.aceitaCheckin", is(true)));

        // sessao obrigatoria quando ha programacao
        checkin(ev, gestor, "{\"codigo\":\"" + ana + "\"}").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("SESSAO_OBRIGATORIA")));

        // QR code (aceita minusculas e texto em volta do codigo)
        checkin(ev, gestor, "{\"codigo\":\"https://x/minha-inscricao?codigo=" + ana.toLowerCase()
                + "\",\"sessaoId\":" + s1 + ",\"metodo\":\"QRCODE\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao", is("REGISTRADA")))
                .andExpect(jsonPath("$.participante.nome", is("Ana Presença")))
                .andExpect(jsonPath("$.participante.metodo", is("QRCODE")))
                .andExpect(jsonPath("$.participante.frequencia", is(66)));
        checkin(ev, gestor, "{\"codigo\":\"" + ana + "\",\"sessaoId\":" + s1 + "}")
                .andExpect(jsonPath("$.situacao", is("JA_REGISTRADA")));
        checkin(ev, gestor, "{\"codigo\":\"EVT-ZZZZZZ\",\"sessaoId\":" + s1 + "}")
                .andExpect(jsonPath("$.situacao", is("NAO_ENCONTRADA")));
        checkin(ev, gestor, "{\"inscricaoId\":" + idCarla + ",\"sessaoId\":" + s1 + "}")
                .andExpect(jsonPath("$.situacao", is("NAO_CONFIRMADA")))
                .andExpect(jsonPath("$.mensagem", is("Inscrição cancelada.")));

        obter(base(ev) + "/presencas?sessaoId=" + s1 + "&filtro=PRESENTES", gestor)
                .andExpect(jsonPath("$.content", hasSize(1))).andExpect(jsonPath("$.content[0].codigo", is(ana)));
        obter(base(ev) + "/presencas?sessaoId=" + s1 + "&filtro=AUSENTES", gestor)
                .andExpect(jsonPath("$.content", hasSize(1))).andExpect(jsonPath("$.content[0].codigo", is(bruno)));
        // cancelada nao aparece nem na busca
        obter(base(ev) + "/presencas?sessaoId=" + s1 + "&termo=Carla", gestor)
                .andExpect(jsonPath("$.content", hasSize(0)));

        // equipe de check-in: registra e desfaz o que ela fez; nao faz lote, PDF nem desfaz o do gestor
        String checkin = usuarioCheckin(ev);
        String r = checkin(ev, checkin, "{\"inscricaoId\":" + idBruno + ",\"sessaoId\":" + s1 + "}")
                .andExpect(jsonPath("$.situacao", is("REGISTRADA"))).andReturn().getResponse()
                .getContentAsString();
        Number presencaBruno = JsonPath.read(r, "$.participante.presencaId");
        String daAna = obter(base(ev) + "/presencas?sessaoId=" + s1 + "&termo=" + ana, gestor).andReturn()
                .getResponse().getContentAsString();
        Number presencaAna = JsonPath.read(daAna, "$.content[0].presencaId");
        mvc.perform(delete(base(ev) + "/presencas/" + presencaAna).header("Authorization", "Bearer " + checkin))
                .andExpect(status().isForbidden());
        mvc.perform(delete(base(ev) + "/presencas/" + presencaBruno).header("Authorization", "Bearer " + checkin))
                .andExpect(status().isNoContent());
        enviar(post(base(ev) + "/presencas/lote"), checkin, lote(s2, true, idAna)).andExpect(status().isForbidden());
        obter(base(ev) + "/presencas/lista.pdf?sessaoId=" + s1, checkin).andExpect(status().isForbidden());

        // lote (lista assinada): carla cancelada falha, os outros entram
        enviar(post(base(ev) + "/presencas/lote"), gestor, lote(s2, true, idAna, idBruno, idCarla))
                .andExpect(status().isOk()).andExpect(jsonPath("$.processados", hasSize(2)))
                .andExpect(jsonPath("$.falhas", hasSize(1)))
                .andExpect(jsonPath("$.falhas[0].id", is(idCarla.intValue())));
        obter(base(ev) + "/presencas?sessaoId=" + s2 + "&termo=" + ana, gestor)
                .andExpect(jsonPath("$.content[0].frequencia", is(100)))
                .andExpect(jsonPath("$.content[0].metodo", is("LISTA")));
        obter(base(ev) + "/presencas?sessaoId=" + s2 + "&termo=" + bruno, gestor)
                .andExpect(jsonPath("$.content[0].frequencia", is(33)));
        enviar(post(base(ev) + "/presencas/lote"), gestor, lote(s2, false, idBruno)).andExpect(status().isOk());
        obter(base(ev) + "/presencas?sessaoId=" + s2 + "&termo=" + bruno, gestor)
                .andExpect(jsonPath("$.content[0].presencaId").doesNotExist())
                .andExpect(jsonPath("$.content[0].frequencia", is(0)));

        // lista em PDF, com acentos
        byte[] pdf = obter(base(ev) + "/presencas/lista.pdf?sessaoId=" + s1, gestor).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF)).andReturn().getResponse()
                .getContentAsByteArray();
        try (var doc = Loader.loadPDF(pdf)) {
            String texto = new PDFTextStripper().getText(doc);
            assertThat(texto).contains("Lista de presença: Manhã").contains("Ana Presença")
                    .contains("Bruno Presença").doesNotContain("Carla").contains("CEILÂNDIA");
        }

        // sessao com presencas nao pode ser excluida
        mvc.perform(delete(base(ev) + "/sessoes/" + s1).header("Authorization", "Bearer " + gestor))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("SESSAO_COM_PRESENCAS")));
    }

    @Test
    void eventoSemProgramacaoUsaPresencaNoEventoTodo() throws Exception {
        Long ev = evento();
        String codigo = inscrever(slug(ev), "Davi Sem Sessão");
        checkin(ev, gestor, "{\"codigo\":\"" + codigo + "\",\"sessaoId\":999999}")
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("SESSAO_INVALIDA")));
        checkin(ev, gestor, "{\"codigo\":\"" + codigo + "\"}").andExpect(jsonPath("$.situacao", is("REGISTRADA")))
                .andExpect(jsonPath("$.participante.frequencia", is(100)));
        obter(base(ev) + "/presencas/painel", gestor).andExpect(jsonPath("$.presentesEvento", is(1)))
                .andExpect(jsonPath("$.sessoes", hasSize(0)));
        obter(base(ev) + "/presencas/lista.pdf", gestor).andExpect(status().isOk());
        byte[] pdf = obter(base(ev) + "/presencas/lista.pdf", gestor).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
    }

    @Test
    void foraDoEscopoNaoAcessa() throws Exception {
        Long ev = evento();
        obter(base(ev) + "/presencas/painel", admin).andExpect(status().isOk());
        String outro = "gestor.presenca.outra@teste.local";
        if (!usuarioRepository.existsByEmailIgnoreCase(outro)) {
            Unidade outra = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Taguatinga PR"))
                    .findFirst().orElseGet(() -> {
                        Unidade n = new Unidade();
                        n.setNome("Taguatinga PR");
                        n.setTipo(com.nexordem.enumerator.TipoUnidade.SUBSECAO);
                        n.setUnidadePai(ceilandia.getUnidadePai());
                        n.setCidade("Taguatinga");
                        n.setUf("DF");
                        return unidadeRepository.save(n);
                    });
            Usuario u = new Usuario();
            u.setEmpresa(EmpresasTeste.oabdf());
            u.setNome("Gestor outra");
            u.setEmail(outro);
            u.setSenhaHash(passwordEncoder.encode(SENHA));
            u.setPerfil(Perfil.GESTOR);
            u.setUnidades(Set.of(outra));
            usuarioRepository.save(u);
        }
        String gestorOutra = token(outro, SENHA);
        obter(base(ev) + "/presencas/painel", gestorOutra).andExpect(status().isForbidden());
        checkin(ev, gestorOutra, "{\"codigo\":\"EVT-AAAAAA\"}").andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------

    private static String base(Long ev) {
        return "/api/v1/eventos/" + ev;
    }

    private static String lote(Long sessao, boolean presente, Long... ids) {
        return "{\"sessaoId\":%d,\"presente\":%s,\"inscricaoIds\":%s}".formatted(sessao, presente, List.of(ids));
    }

    private ResultActions checkin(Long ev, String token, String json) throws Exception {
        return enviar(post(base(ev) + "/presencas/checkin"), token, json);
    }

    private Long evento() throws Exception {
        LocalDateTime inicio = LocalDateTime.now().plusDays(10).withHour(9).withMinute(0).withSecond(0).withNano(0);
        String titulo = "Evento presença " + UUID.randomUUID().toString().substring(0, 8);
        String json = """
                {"unidadeId":%d,"titulo":"%s","tipo":"CURSO","modalidade":"PRESENCIAL",
                 "dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,"local":"Auditório",
                 "permiteListaEspera":false,"gratuito":true,"valorBase":null,
                 "horasLimiteCancelamento":24,"frequenciaMinimaCertificado":75,"publico":true}"""
                .formatted(ceilandia.getId(), titulo, inicio, inicio.plusHours(6));
        Long id = ((Number) JsonPath.read(enviar(post("/api/v1/eventos"), gestor, json)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        enviar(post(base(id) + "/publicar"), gestor, "").andExpect(status().isOk());
        return id;
    }

    private String slug(Long ev) throws Exception {
        return JsonPath.read(obter(base(ev), gestor).andReturn().getResponse().getContentAsString(), "$.slug");
    }

    private Long sessao(Long ev, String titulo, LocalDateTime inicio, LocalDateTime fim) throws Exception {
        String r = enviar(post(base(ev) + "/sessoes"), gestor,
                "{\"titulo\":\"%s\",\"inicio\":\"%s\",\"fim\":\"%s\",\"cargaHoraria\":null}".formatted(titulo, inicio,
                        fim))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(r, "$.id")).longValue();
    }

    private String inscrever(String slug, String nome) throws Exception {
        String cpf = InscricaoEventoIntegrationTest.cpf();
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

    private Long id(String codigo) {
        return inscricoes.findByCodigo(codigo).orElseThrow().getId();
    }

    /** Cria uma pessoa na equipe com funcao CHECKIN e acesso ao sistema; devolve o token dela. */
    private String usuarioCheckin(Long ev) throws Exception {
        String oab = String.valueOf(SEQ.incrementAndGet());
        String pessoa = enviar(post("/api/v1/pessoas"), gestor, "{\"nomeCompleto\":\"Porteiro " + oab
                + "\",\"oabNumero\":\"" + oab + "\",\"tipo\":\"ADVOGADO\"}").andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        Number pessoaId = JsonPath.read(pessoa, "$.id");
        String equipe = enviar(post(base(ev) + "/equipe"), gestor,
                "{\"pessoaId\":%d,\"funcao\":\"CHECKIN\",\"sessaoId\":null}".formatted(pessoaId.longValue()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number equipeId = JsonPath.read(equipe, "$.id");
        String email = "checkin" + oab + "@teste.local";
        enviar(put(base(ev) + "/equipe/" + equipeId + "/acesso"), gestor,
                "{\"email\":\"" + email + "\",\"senha\":\"Senha#Check1\"}").andExpect(status().isOk());
        return token(email, "Senha#Check1");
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
