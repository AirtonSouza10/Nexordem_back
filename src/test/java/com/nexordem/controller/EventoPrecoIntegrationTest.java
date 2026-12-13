package com.nexordem.controller;

import com.nexordem.EmpresasTeste;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.ComissaoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "api.arquivos.diretorio=target/arquivos-teste")
class EventoPrecoIntegrationTest {

    private static final String SENHA = "Senha#Gestor1";
    private static final String GESTOR_CEI = "gestor.cei.preco@teste.local";
    private static final String GESTOR_OUTRA = "gestor.outra.preco@teste.local";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private UnidadeRepository unidadeRepository;
    @Autowired
    private ComissaoRepository comissaoRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Unidade ceilandia;
    private Unidade outra;
    private String admin;
    private String gestor;
    private String gestorOutra;

    @BeforeEach
    void preparar() throws Exception {
        ceilandia = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Ceilândia")).findFirst()
                .orElseThrow();
        Unidade sede = unidadeRepository.findAll().stream().filter(u -> u.getTipo() == TipoUnidade.SEDE).findFirst()
                .orElseThrow();
        outra = unidadeRepository.findAll().stream().filter(u -> u.getNome().equals("Gama Preço"))
                .findFirst().orElseGet(() -> {
                    Unidade u = new Unidade();
                    u.setNome("Gama Preço");
                    u.setTipo(TipoUnidade.SUBSECAO);
                    u.setUnidadePai(sede);
                    return unidadeRepository.save(u);
                });
        criarGestor(GESTOR_CEI, ceilandia);
        criarGestor(GESTOR_OUTRA, outra);
        admin = token("admin@teste.local", "SenhaAdminTeste#1");
        gestor = token(GESTOR_CEI, SENHA);
        gestorOutra = token(GESTOR_OUTRA, SENHA);
    }

    // ------------------------------------------------------------------

    @Test
    void categoriasSoAdminAltera() throws Exception {
        obter("/api/v1/categorias-participante?ativo=true", gestor).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo == 'ESTUDANTE')].exigeComprovante", is(List.of(true))));
        String nome = "Professor " + UUID.randomUUID().toString().substring(0, 6);
        String json = "{\"nome\":\"" + nome + "\",\"exigeComprovante\":true}";
        enviar(post("/api/v1/categorias-participante"), gestor, json).andExpect(status().isForbidden());
        Long id = id(enviar(post("/api/v1/categorias-participante"), admin, json).andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo", is(nome.toUpperCase().replace(' ', '_')))));
        enviar(post("/api/v1/categorias-participante"), admin, json).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("CATEGORIA_DUPLICADA")));
        enviar(patch(id), admin, "{\"ativo\":false}").andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo", is(false)));
        obter("/api/v1/categorias-participante?ativo=true", gestor)
                .andExpect(jsonPath("$[?(@.id == " + id + ")]", hasSize(0)));
    }

    @Test
    void lotesRegrasESimulacao() throws Exception {
        Long ev = eventoPago(gestor, "400.00");
        Long estudante = categoria("ESTUDANTE");
        Long advogado = categoria("ADVOGADO");
        LocalDateTime agora = LocalDateTime.now().withNano(0);

        // sem lote: valor base do evento
        simular(ev, advogado, null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorBase", is(400.0))).andExpect(jsonPath("$.valorFinal", is(400.0)));

        // 1o lote vigente
        enviar(post("/api/v1/eventos/" + ev + "/lotes"), gestor, lote("1º lote", "300.00", agora.minusDays(1),
                agora.plusDays(10))).andExpect(status().isCreated()).andExpect(jsonPath("$.vigenteAgora", is(true)));
        enviar(post("/api/v1/eventos/" + ev + "/lotes"), gestor, lote("2º lote", "350.00", agora.plusDays(10),
                agora.minusDays(1))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("DATAS_INVALIDAS")));

        // regras
        enviar(post("/api/v1/eventos/" + ev + "/regras-desconto"), gestor,
                regra("Estudante", "PERCENTUAL", "50", "CATEGORIA", "\"categoriaId\":" + estudante))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.categoriaNome", is("Estudante")));
        enviar(post("/api/v1/eventos/" + ev + "/regras-desconto"), gestor,
                regra("Cupom OAB10", "PERCENTUAL", "10", "CUPOM", "\"codigoCupom\":\"oab10\",\"cumulativa\":true"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.codigoCupom", is("OAB10")));
        enviar(post("/api/v1/eventos/" + ev + "/regras-desconto"), gestor,
                regra("Repetido", "VALOR_FIXO", "5", "CUPOM", "\"codigoCupom\":\"OAB10\""))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("CUPOM_DUPLICADO")));
        enviar(post("/api/v1/eventos/" + ev + "/regras-desconto"), gestor,
                regra("Demais", "PERCENTUAL", "150", "CATEGORIA", "\"categoriaId\":" + advogado))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("PERCENTUAL_INVALIDO")));
        enviar(post("/api/v1/eventos/" + ev + "/regras-desconto"), gestor,
                regra("Lista", "ISENCAO", null, "LISTA_CPF", "\"cpfs\":[\"111.111.111-11\"]"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo", is("CPF_INVALIDO")));
        Long lista = id(enviar(post("/api/v1/eventos/" + ev + "/regras-desconto"), gestor,
                regra("Convidados", "ISENCAO", "99", "LISTA_CPF", "\"cpfs\":[\"529.982.247-25\"],\"categoriaId\":"
                        + estudante))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.valor", is((Object) null)))
                .andExpect(jsonPath("$.categoriaId", is((Object) null)))
                .andExpect(jsonPath("$.cpfs[0]", is("52998224725"))));

        // comissao de outra unidade nao vale
        Comissao alheia = new Comissao();
        alheia.setUnidade(outra);
        alheia.setNome("Comissão Preço " + UUID.randomUUID().toString().substring(0, 6));
        comissaoRepository.save(alheia);
        enviar(post("/api/v1/eventos/" + ev + "/regras-desconto"), gestor,
                regra("Membros", "PERCENTUAL", "30", "MEMBRO_COMISSAO", "\"comissaoId\":" + alheia.getId()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("COMISSAO_OUTRA_UNIDADE")));

        // simulacoes: estudante 50% de 300 vence o cupom de 10%
        simular(ev, estudante, "oab10", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorBase", is(300.0))).andExpect(jsonPath("$.loteNome", is("1º lote")))
                .andExpect(jsonPath("$.valorFinal", is(150.0))).andExpect(jsonPath("$.exigeComprovante", is(true)))
                .andExpect(jsonPath("$.descontos", hasSize(1)));
        simular(ev, advogado, "OAB10", null).andExpect(jsonPath("$.valorFinal", is(270.0)));
        simular(ev, advogado, "NAOEXISTE", null).andExpect(jsonPath("$.cupomInvalido", is(true)))
                .andExpect(jsonPath("$.valorFinal", is(300.0)));
        simular(ev, advogado, null, "529.982.247-25").andExpect(jsonPath("$.isento", is(true)))
                .andExpect(jsonPath("$.valorFinal", is(0.0)));

        // outro gestor nao ve nem altera
        obter("/api/v1/eventos/" + ev + "/regras-desconto", gestorOutra).andExpect(status().isForbidden());
        enviar(delete("/api/v1/eventos/" + ev + "/regras-desconto/" + lista), gestorOutra, "")
                .andExpect(status().isForbidden());
        enviar(delete("/api/v1/eventos/" + ev + "/regras-desconto/" + lista), gestor, "")
                .andExpect(status().isNoContent());
        obter("/api/v1/eventos/" + ev + "/regras-desconto", gestor).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void descontosPadraoImportarEDuplicar() throws Exception {
        String sufixo = UUID.randomUUID().toString().substring(0, 6);
        String doSistema = regra("Jovem advocacia " + sufixo, "PERCENTUAL", "50", "CATEGORIA",
                "\"categoriaId\":" + categoria("ADVOGADO_JOVEM"));
        enviar(post("/api/v1/regras-desconto"), gestor, doSistema).andExpect(status().isForbidden());
        Long sistema = id(enviar(post("/api/v1/regras-desconto"), admin, doSistema).andExpect(status().isCreated()));

        String daUnidade = regra("Primeiros 10 " + sufixo, "VALOR_FIXO", "20", "PRIMEIROS_N",
                "\"limiteUsos\":10,\"unidadeId\":" + ceilandia.getId());
        enviar(post("/api/v1/regras-desconto"), gestorOutra, daUnidade).andExpect(status().isForbidden());
        Long unidade = id(enviar(post("/api/v1/regras-desconto"), gestor, daUnidade).andExpect(status().isCreated())
                .andExpect(jsonPath("$.unidadeNome", is("Ceilândia"))));
        obter("/api/v1/regras-desconto", gestorOutra).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + unidade + ")]", hasSize(0)))
                .andExpect(jsonPath("$[?(@.id == " + sistema + ")]", hasSize(1)));
        enviar(put("/api/v1/regras-desconto/" + sistema), gestor, doSistema).andExpect(status().isForbidden());

        Long ev = eventoPago(gestor, "200.00");
        obter("/api/v1/eventos/" + ev + "/regras-desconto/modelos", gestor)
                .andExpect(jsonPath("$[?(@.id == " + unidade + ")]", hasSize(1)));
        enviar(post("/api/v1/eventos/" + ev + "/regras-desconto/importar"), gestor,
                "{\"regraIds\":[" + sistema + "," + unidade + "]}").andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(2)));
        enviar(post("/api/v1/eventos/" + ev + "/lotes"), gestor, lote("Lote único", "180.00", null, null))
                .andExpect(status().isCreated());
        obter("/api/v1/eventos/" + ev + "/regras-desconto", gestor).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].eventoId", is(ev.intValue())));

        // evento de outra unidade nao importa modelo de Ceilandia
        Long evOutra = eventoPagoNa(gestorOutra, outra.getId(), "100.00");
        enviar(post("/api/v1/eventos/" + evOutra + "/regras-desconto/importar"), gestorOutra,
                "{\"regraIds\":[" + unidade + "]}").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo", is("MODELO_INVALIDO")));

        // duplicar leva lotes e regras
        Long copia = id(enviar(post("/api/v1/eventos/" + ev + "/duplicar"), gestor, "")
                .andExpect(status().isCreated()));
        obter("/api/v1/eventos/" + copia + "/lotes", gestor).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].valor", is(180.0)));
        obter("/api/v1/eventos/" + copia + "/regras-desconto", gestor).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].usosRealizados", is(0)));
    }

    // ------------------------------------------------------------------

    private ResultActions simular(Long ev, Long categoriaId, String cupom, String cpf) throws Exception {
        return enviar(post("/api/v1/eventos/" + ev + "/simular-preco"), gestor,
                "{\"categoriaId\":%d,\"cupom\":%s,\"cpf\":%s}".formatted(categoriaId, texto(cupom), texto(cpf)));
    }

    private Long categoria(String codigo) throws Exception {
        String json = obter("/api/v1/categorias-participante", admin).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.get(0).longValue();
    }

    private Long eventoPago(String token, String valor) throws Exception {
        return eventoPagoNa(token, ceilandia.getId(), valor);
    }

    private Long eventoPagoNa(String token, Long unidadeId, String valor) throws Exception {
        LocalDateTime inicio = LocalDateTime.now().plusDays(30).withNano(0);
        String json = """
                {"unidadeId":%d,"titulo":"Congresso %s","tipo":"CONGRESSO","modalidade":"PRESENCIAL",
                 "dataInicio":"%s","dataFim":"%s","cargaHorariaManual":false,"capacidade":100,
                 "permiteListaEspera":false,"gratuito":false,"valorBase":%s,"horasLimiteCancelamento":24,
                 "frequenciaMinimaCertificado":75,"publico":true}"""
                .formatted(unidadeId, UUID.randomUUID().toString().substring(0, 6), inicio, inicio.plusDays(1), valor);
        return id(enviar(post("/api/v1/eventos"), token, json).andExpect(status().isCreated()));
    }

    private static String lote(String nome, String valor, LocalDateTime inicio, LocalDateTime fim) {
        return "{\"nome\":\"%s\",\"valor\":%s,\"inicioVigencia\":%s,\"fimVigencia\":%s}".formatted(nome, valor,
                inicio == null ? "null" : "\"" + inicio + "\"", fim == null ? "null" : "\"" + fim + "\"");
    }

    private static String regra(String nome, String tipo, String valor, String criterio, String extra) {
        return "{\"nome\":\"%s\",\"tipo\":\"%s\",\"valor\":%s,\"criterio\":\"%s\",%s}".formatted(nome, tipo,
                valor == null ? "null" : valor, criterio, extra);
    }

    private static String texto(String v) {
        return v == null ? "null" : "\"" + v + "\"";
    }

    private static MockHttpServletRequestBuilder patch(Long categoriaId) {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .patch("/api/v1/categorias-participante/" + categoriaId + "/status");
    }

    private void criarGestor(String email, Unidade unidade) {
        if (usuarioRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        Usuario u = new Usuario();
        u.setEmpresa(EmpresasTeste.oabdf());
        u.setNome("Gestor " + email);
        u.setEmail(email);
        u.setSenhaHash(passwordEncoder.encode(SENHA));
        u.setPerfil(Perfil.GESTOR);
        u.setUnidades(Set.of(unidade));
        usuarioRepository.save(u);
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
