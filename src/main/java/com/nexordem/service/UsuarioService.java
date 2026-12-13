package com.nexordem.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.SistemaDisponivelDTO;
import com.nexordem.dto.UsuarioRequestDTO;
import com.nexordem.dto.UsuarioResponseDTO;
import com.nexordem.entidade.AcessoSistema;
import com.nexordem.entidade.EmpresaSistema;
import com.nexordem.entidade.Sistema;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.PapelPlataforma;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.SituacaoLiberacao;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.hub.CatalogoSistemas;
import com.nexordem.mapper.UsuarioMapper;
import com.nexordem.repository.EmpresaRepository;
import com.nexordem.repository.EmpresaSistemaRepository;
import com.nexordem.repository.SistemaRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.security.UsuarioLogadoUtil;

import jakarta.persistence.criteria.JoinType;
import lombok.RequiredArgsConstructor;

/**
 * Usuarios da empresa, geridos pelo administrador dela (SUPER_ADMIN no controller): dados, unidades e o acesso a cada
 * sistema liberado para a empresa. Regras: so sistemas liberados, so perfis que o sistema aceita, nunca
 * ADMIN_MASTER, e o administrador nao tira o proprio acesso de administrador.
 */
@Service
@RequiredArgsConstructor
public class UsuarioService {

    private static final String ENTIDADE = "Usuario";

    private final UsuarioRepository usuarioRepository;
    private final UnidadeRepository unidadeRepository;
    private final UsuarioMapper usuarioMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoria;
    private final SistemaRepository sistemaRepository;
    private final EmpresaSistemaRepository liberacoes;
    private final EmpresaRepository empresaRepository;

    @Transactional(readOnly = true)
    public Page<UsuarioResponseDTO> listar(String termo, Perfil perfil, Boolean ativo, Long unidadeId,
            Pageable pageable) {
        // so os usuarios da empresa de quem consulta (o master, sem empresa, nunca aparece)
        Long empresaId = empresaDoLogado();
        Specification<Usuario> spec = (root, query, cb) -> cb.equal(root.get("empresa").get("id"), empresaId);
        if (termo != null && !termo.isBlank()) {
            String t = "%" + termo.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(cb.like(cb.lower(root.get("nome")), t),
                    cb.like(cb.lower(root.get("email")), t)));
        }
        if (perfil != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("perfil"), perfil));
        }
        if (ativo != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("ativo"), ativo));
        }
        if (unidadeId != null) {
            spec = spec.and((root, query, cb) -> {
                query.distinct(true);
                return cb.equal(root.join("unidades", JoinType.INNER).get("id"), unidadeId);
            });
        }
        Map<Long, Sistema> sistemas = catalogo();
        return usuarioRepository.findAll(spec, pageable).map(u -> usuarioMapper.toResponse(u, sistemas));
    }

    @Transactional(readOnly = true)
    public UsuarioResponseDTO buscar(Long id) {
        return resposta(carregar(id));
    }

    /** Sistemas liberados para a empresa (ativos), com os perfis que cada um aceita. */
    @Transactional(readOnly = true)
    public List<SistemaDisponivelDTO> sistemasDisponiveis() {
        return liberadosDaEmpresa().stream()
                .map(s -> new SistemaDisponivelDTO(s.getCodigo(), s.getNome(), s.getIcone(), s.getCor(),
                        CatalogoSistemas.perfis(s.getCodigo()).stream().sorted().toList()))
                .toList();
    }

    @Transactional
    public UsuarioResponseDTO criar(UsuarioRequestDTO dto) {
        String email = normalizarEmail(dto.email());
        if (usuarioRepository.existsByEmailIgnoreCase(email)) {
            throw new NegocioException("EMAIL_DUPLICADO", "Já existe um usuário com este e-mail.");
        }
        if (dto.senha() == null || dto.senha().isBlank()) {
            throw new NegocioException("SENHA_OBRIGATORIA", "Informe a senha do novo usuário.");
        }
        exigirEmpresaAtiva();
        Usuario usuario = new Usuario();
        usuario.setEmpresa(UsuarioLogadoUtil.getUsuarioLogado().getEmpresa());
        usuario.setNome(dto.nome().trim());
        usuario.setEmail(email);
        usuario.setSenhaHash(passwordEncoder.encode(dto.senha()));
        Perfil perfilGestao = aplicarAcessos(usuario, dto);
        usuario.setUnidades(resolverUnidades(perfilGestao, dto.unidadeIds()));
        usuarioRepository.save(usuario);

        UsuarioResponseDTO resposta = resposta(usuario);
        auditoria.registrar(ENTIDADE, usuario.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public UsuarioResponseDTO atualizar(Long id, UsuarioRequestDTO dto) {
        Usuario usuario = carregar(id);
        String email = normalizarEmail(dto.email());
        if (!email.equalsIgnoreCase(usuario.getEmail()) && usuarioRepository.existsByEmailIgnoreCase(email)) {
            throw new NegocioException("EMAIL_DUPLICADO", "Já existe um usuário com este e-mail.");
        }
        exigirEmpresaAtiva();
        if (isProprio(id) && !continuaAdministrador(dto)) {
            throw new NegocioException("ALTERAR_PROPRIO_PERFIL",
                    "Você não pode tirar o seu próprio acesso de administrador da empresa.");
        }

        UsuarioResponseDTO antes = resposta(usuario);
        usuario.setNome(dto.nome().trim());
        usuario.setEmail(email);
        Perfil perfilGestao = aplicarAcessos(usuario, dto);
        usuario.setUnidades(resolverUnidades(perfilGestao, dto.unidadeIds()));
        if (dto.senha() != null && !dto.senha().isBlank()) {
            usuario.setSenhaHash(passwordEncoder.encode(dto.senha()));
        }
        usuarioRepository.saveAndFlush(usuario);

        UsuarioResponseDTO depois = resposta(usuario);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public UsuarioResponseDTO alterarStatus(Long id, boolean ativo) {
        if (!ativo && isProprio(id)) {
            throw new NegocioException("INATIVAR_PROPRIO_USUARIO", "Você não pode inativar o seu próprio usuário.");
        }
        Usuario usuario = carregar(id);
        UsuarioResponseDTO antes = resposta(usuario);
        usuario.setAtivo(ativo);
        usuarioRepository.saveAndFlush(usuario);

        UsuarioResponseDTO depois = resposta(usuario);
        auditoria.registrar(ENTIDADE, id, ativo ? AcaoAuditoria.EDICAO : AcaoAuditoria.INATIVACAO, antes, depois);
        return depois;
    }

    // ------------------------------------------------------------------

    /**
     * Grava o papel e os acessos pedidos e devolve o perfil no sistema atual (GESTAO_COMISSOES_EVENTOS), que decide
     * as unidades; nulo se o usuario nao tiver acesso a ele.
     */
    private Perfil aplicarAcessos(Usuario usuario, UsuarioRequestDTO dto) {
        if (Boolean.TRUE.equals(dto.administrador())) {
            usuario.setPerfil(Perfil.SUPER_ADMIN);
            return Perfil.SUPER_ADMIN;
        }
        if (dto.acessos() == null) {
            // formato antigo: um perfil, no sistema atual
            if (dto.perfil() == null) {
                throw new NegocioException("PERFIL_OBRIGATORIO", "Informe o perfil ou o acesso aos sistemas.");
            }
            validarPerfil(dto.perfil());
            usuario.setPerfil(dto.perfil());
            return dto.perfil();
        }
        if (dto.acessos().isEmpty()) {
            throw new NegocioException("ACESSO_OBRIGATORIO", "Dê acesso a pelo menos um sistema.");
        }
        Map<String, Sistema> liberados = liberadosDaEmpresa().stream()
                .collect(Collectors.toMap(Sistema::getCodigo, Function.identity()));
        Map<Long, Perfil> pedidos = new HashMap<>();
        for (UsuarioRequestDTO.Acesso a : dto.acessos()) {
            Sistema sistema = liberados.get(a.sistema());
            if (sistema == null) {
                throw new NegocioException("SISTEMA_NAO_LIBERADO",
                        "O sistema " + a.sistema() + " não está liberado para a sua empresa.");
            }
            if (!CatalogoSistemas.perfis(sistema.getCodigo()).contains(a.perfil())) {
                throw new NegocioException("PERFIL_INVALIDO",
                        "O perfil informado não existe no sistema " + sistema.getNome() + ".");
            }
            if (pedidos.put(sistema.getId(), a.perfil()) != null) {
                throw new NegocioException("SISTEMA_REPETIDO", "O sistema " + sistema.getNome() + " veio repetido.");
            }
        }
        Perfil perfilGestao = pedidos.get(Sistema.ID_GESTAO_COMISSOES_EVENTOS);
        // o perfil gravado (formato antigo) acompanha o sistema atual; sem acesso a ele, fica o que ja era
        Perfil anterior = usuario.getPapel() == PapelPlataforma.MEMBRO ? usuario.getPerfilGravado() : null;
        Perfil base = perfilGestao != null ? perfilGestao : anterior != null ? anterior : pedidos.values().iterator().next();
        Map<Long, AcessoSistema> antigos = new HashMap<>(usuario.getAcessos());
        usuario.setPerfil(base);
        usuario.getAcessos().clear();
        // sistemas fora do pedido ficam desligados (o perfil e guardado para religar depois)
        antigos.forEach((sistemaId, acesso) -> usuario.getAcessos().put(sistemaId,
                new AcessoSistema(acesso.getPerfil(), false)));
        pedidos.forEach((sistemaId, perfil) -> usuario.getAcessos().put(sistemaId,
                new AcessoSistema(perfil.name(), true)));
        return perfilGestao;
    }

    /** O proprio administrador so pode se salvar continuando administrador. */
    private static boolean continuaAdministrador(UsuarioRequestDTO dto) {
        if (dto.administrador() != null || dto.acessos() != null) {
            return Boolean.TRUE.equals(dto.administrador());
        }
        return dto.perfil() == Perfil.SUPER_ADMIN;
    }

    /** Sistemas liberados (situacao ativa) e ativos no catalogo para a empresa de quem esta logado. */
    private List<Sistema> liberadosDaEmpresa() {
        return liberacoes.findByEmpresaComSistema(empresaDoLogado()).stream()
                .filter(l -> l.getSituacao() == SituacaoLiberacao.ATIVA)
                .map(EmpresaSistema::getSistema)
                .filter(Sistema::isAtivo)
                .toList();
    }

    private Map<Long, Sistema> catalogo() {
        return sistemaRepository.findAll().stream().collect(Collectors.toMap(Sistema::getId, Function.identity()));
    }

    private UsuarioResponseDTO resposta(Usuario usuario) {
        return usuarioMapper.toResponse(usuario, catalogo());
    }

    /** Empresa suspensa nao altera usuarios (o login ja e bloqueado; isto cobre um token ainda valido). */
    private void exigirEmpresaAtiva() {
        boolean ativa = empresaRepository.findById(empresaDoLogado()).map(e -> e.isAtiva()).orElse(false);
        if (!ativa) {
            throw new AcessoNegadoException("EMPRESA_SUSPENSA", "O acesso da sua empresa está suspenso.");
        }
    }

    private Usuario carregar(Long id) {
        Long empresaId = empresaDoLogado();
        return usuarioRepository.findById(id).filter(u -> u.getPerfil() != Perfil.ADMIN_MASTER)
                .filter(u -> u.getEmpresa() != null && u.getEmpresa().getId().equals(empresaId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", id));
    }

    private static Long empresaDoLogado() {
        var empresa = UsuarioLogadoUtil.getUsuarioLogado().getEmpresa();
        if (empresa == null) {
            throw new AcessoNegadoException("Somente usuários de uma empresa gerenciam usuários.");
        }
        return empresa.getId();
    }

    /** O administrador master so e criado pela configuracao da plataforma, nunca por este cadastro. */
    private static void validarPerfil(Perfil perfil) {
        if (perfil == Perfil.ADMIN_MASTER) {
            throw new NegocioException("PERFIL_INVALIDO", "Este perfil não pode ser atribuído por aqui.");
        }
    }

    private boolean isProprio(Long id) {
        return id.equals(UsuarioLogadoUtil.getUsuarioLogado().getId());
    }

    private static String normalizarEmail(String email) {
        return email.trim().toLowerCase();
    }

    private Set<Unidade> resolverUnidades(Perfil perfil, Set<Long> ids) {
        if (perfil == null) {
            return new HashSet<>(); // sem acesso ao sistema atual: as unidades sao dele
        }
        if (perfil == Perfil.SUPER_ADMIN) {
            return new HashSet<>(); // administrador enxerga todas as unidades
        }
        if (perfil == Perfil.EQUIPE_EVENTO) {
            return new HashSet<>(); // so acessa os eventos em que esta na equipe
        }
        if (ids == null || ids.isEmpty()) {
            throw new NegocioException("UNIDADE_OBRIGATORIA", "Vincule o gestor a pelo menos uma unidade.");
        }
        List<Unidade> unidades = unidadeRepository.findAllById(ids);
        if (unidades.size() != ids.size()) {
            throw new NegocioException("UNIDADE_INEXISTENTE", "Uma ou mais unidades informadas não existem.");
        }
        Long empresaId = empresaDoLogado();
        if (unidades.stream().anyMatch(u -> !u.getEmpresa().getId().equals(empresaId))) {
            throw new NegocioException("UNIDADE_INEXISTENTE", "Uma ou mais unidades informadas não existem.");
        }
        if (unidades.stream().anyMatch(u -> !u.isAtivo())) {
            throw new NegocioException("UNIDADE_INATIVA", "Não é possível vincular uma unidade inativa.");
        }
        return new HashSet<>(unidades);
    }
}
