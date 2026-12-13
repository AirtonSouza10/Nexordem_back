package com.nexordem.hub;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.nexordem.EmpresasTeste;
import com.nexordem.TestcontainersConfiguration;
import com.nexordem.entidade.Empresa;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.repository.EmpresaRepository;
import com.nexordem.repository.EmpresaSistemaRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

/**
 * Fase 3 do hub: acesso por sistema decidido no banco a cada requisicao. Empresa suspensa, sistema nao liberado (ou
 * fora da vigencia) e usuario sem o sistema sao recusados no login e nas requisicoes, com codigo proprio.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AcessoPorSistemaIntegrationTest {

    private static final String SENHA = "SenhaFase3#Teste";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private EmpresaRepository empresas;
    @Autowired
    private EmpresaSistemaRepository liberacoes;
    @Autowired
    private UnidadeRepository unidades;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private PasswordEncoder encoder;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void meDevolvePapelEmpresaESistemasComOPerfilEmCadaUm() throws Exception {
        String admin = token("admin@teste.local", "SenhaAdminTeste#1");
        ler("/api/v1/auth/me", admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil", is("SUPER_ADMIN")))
                .andExpect(jsonPath("$.papel", is("ADMIN_EMPRESA")))
                .andExpect(jsonPath("$.empresa.slug", is("oabdf")))
                .andExpect(jsonPath("$.sistemas[0].codigo", is("GESTAO_COMISSOES_EVENTOS")))
                .andExpect(jsonPath("$.sistemas[0].rotaEntrada", is("/inicio")))
                .andExpect(jsonPath("$.sistemas[0].perfil", is("SUPER_ADMIN")));

        Empresa oab = empresas.findById(Empresa.ID_OABDF).orElseThrow();
        String gestor = token(usuario("gestor.f3@teste.local", oab, Perfil.GESTOR, unidadeDe(oab)).getEmail(), SENHA);
        ler("/api/v1/auth/me", gestor).andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil", is("GESTOR")))
                .andExpect(jsonPath("$.papel", is("MEMBRO")))
                .andExpect(jsonPath("$.sistemas[0].perfil", is("GESTOR")));
    }

    @Test
    void perfilAlteradoNoBancoValeNaProximaRequisicaoSemNovoLogin() throws Exception {
        Empresa oab = empresas.findById(Empresa.ID_OABDF).orElseThrow();
        Usuario u = usuario("muda.perfil@teste.local", oab, Perfil.GESTOR, unidadeDe(oab));
        String token = token(u.getEmail(), SENHA);
        ler("/api/v1/pessoas", token).andExpect(status().isOk());

        jdbc.update("update usuario_sistema set perfil = 'MARKETING' where usuario_id = ?", u.getId());
        // marketing so acessa o Mailing: o mesmo token passa a ser recusado
        ler("/api/v1/pessoas", token).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("ACESSO_NEGADO")));

        jdbc.update("update usuario_sistema set ativo = false where usuario_id = ?", u.getId());
        ler("/api/v1/mailing/contatos?unidadeId=1", token).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("SISTEMA_SEM_ACESSO")));
        // as rotas comuns do hub continuam abertas (o front mostra a mensagem certa)
        ler("/api/v1/auth/me", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.sistemas.length()", is(0)));
        login(u.getEmail(), SENHA).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("SEM_SISTEMA_LIBERADO")));
    }

    @Test
    void empresaSuspensaNaoEntraENemUsaTokenAntigo() throws Exception {
        Empresa e = empresa("empresa-suspensa");
        EmpresasTeste.liberarSistemaAtual(liberacoes, e);
        Usuario admin = usuario("admin@empresa-suspensa.local", e, Perfil.SUPER_ADMIN, null);
        String token = token(admin.getEmail(), SENHA);
        ler("/api/v1/unidades", token).andExpect(status().isOk());

        jdbc.update("update empresa set situacao = 'SUSPENSA' where id = ?", e.getId());
        ler("/api/v1/unidades", token).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("EMPRESA_SUSPENSA")));
        login(admin.getEmail(), SENHA).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("EMPRESA_SUSPENSA")));
        ler("/api/v1/auth/me", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.sistemas.length()", is(0)));
    }

    @Test
    void sistemaRetiradoOuForaDaVigenciaBloqueiaNaHora() throws Exception {
        Empresa e = empresa("empresa-sem-sistema");
        Usuario admin = usuario("admin@empresa-sem-sistema.local", e, Perfil.SUPER_ADMIN, null);
        // sem nenhum sistema liberado: nao entra
        login(admin.getEmail(), SENHA).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("SEM_SISTEMA_LIBERADO")));

        EmpresasTeste.liberarSistemaAtual(liberacoes, e);
        String token = token(admin.getEmail(), SENHA);
        ler("/api/v1/unidades", token).andExpect(status().isOk());

        // vigencia vencida
        jdbc.update("update empresa_sistema set fim = current_date - 1 where empresa_id = ?", e.getId());
        ler("/api/v1/unidades", token).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("SISTEMA_NAO_LIBERADO")));

        // liberacao suspensa (o sistema foi retirado): os dados ficam, o acesso nao
        jdbc.update("update empresa_sistema set fim = null, situacao = 'SUSPENSA' where empresa_id = ?", e.getId());
        ler("/api/v1/unidades", token).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo", is("SISTEMA_NAO_LIBERADO")));

        jdbc.update("update empresa_sistema set situacao = 'ATIVA' where empresa_id = ?", e.getId());
        ler("/api/v1/unidades", token).andExpect(status().isOk());
    }

    @Test
    void masterEntraSemEmpresaENaoUsaOsSistemas() throws Exception {
        if (!usuarios.existsByEmailIgnoreCase("master.f3@teste.local")) {
            Usuario m = new Usuario();
            m.setNome("Master F3");
            m.setEmail("master.f3@teste.local");
            m.setSenhaHash(encoder.encode(SENHA));
            m.setPerfil(Perfil.ADMIN_MASTER);
            usuarios.save(m);
        }
        String token = token("master.f3@teste.local", SENHA);
        ler("/api/v1/auth/me", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.papel", is("ADMIN_MASTER")))
                .andExpect(jsonPath("$.empresa", nullValue()))
                .andExpect(jsonPath("$.sistemas.length()", is(0)));
        ler("/api/v1/unidades", token).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ apoio

    private Empresa empresa(String slug) {
        return empresas.findBySlug(slug).orElseGet(() -> {
            Empresa e = new Empresa();
            e.setNome(slug);
            e.setNomeExibicao(slug);
            e.setSlug(slug);
            return empresas.save(e);
        });
    }

    private Unidade unidadeDe(Empresa e) {
        return unidades.findAll().stream().filter(u -> u.getEmpresa().getId().equals(e.getId())
                && u.getTipo() == TipoUnidade.SEDE).findFirst().orElseThrow();
    }

    private Usuario usuario(String email, Empresa empresa, Perfil perfil, Unidade unidade) {
        return usuarios.findByEmailIgnoreCase(email).orElseGet(() -> {
            Usuario u = new Usuario();
            u.setEmpresa(empresa);
            u.setNome(email);
            u.setEmail(email);
            u.setSenhaHash(encoder.encode(SENHA));
            u.setPerfil(perfil);
            u.setUnidades(unidade == null ? Set.of() : Set.of(unidade));
            return usuarios.save(u);
        });
    }

    private ResultActions login(String email, String senha) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}"));
    }

    private String token(String email, String senha) throws Exception {
        String json = login(email, senha).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accessToken");
    }

    private ResultActions ler(String url, String token) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + token));
    }
}
