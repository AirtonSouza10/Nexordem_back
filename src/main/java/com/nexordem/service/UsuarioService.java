package com.nexordem.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.UsuarioRequestDTO;
import com.nexordem.dto.UsuarioResponseDTO;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.Perfil;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mapper.UsuarioMapper;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.security.UsuarioLogadoUtil;

import jakarta.persistence.criteria.JoinType;
import lombok.RequiredArgsConstructor;

/** Cadastro de usuarios (gestores). Acesso restrito ao SUPER_ADMIN no controller. */
@Service
@RequiredArgsConstructor
public class UsuarioService {

    private static final String ENTIDADE = "Usuario";

    private final UsuarioRepository usuarioRepository;
    private final UnidadeRepository unidadeRepository;
    private final UsuarioMapper usuarioMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoria;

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
        return usuarioRepository.findAll(spec, pageable).map(usuarioMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public UsuarioResponseDTO buscar(Long id) {
        return usuarioMapper.toResponse(carregar(id));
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
        validarPerfil(dto.perfil());
        Usuario usuario = new Usuario();
        usuario.setEmpresa(UsuarioLogadoUtil.getUsuarioLogado().getEmpresa());
        usuario.setNome(dto.nome().trim());
        usuario.setEmail(email);
        usuario.setSenhaHash(passwordEncoder.encode(dto.senha()));
        usuario.setPerfil(dto.perfil());
        usuario.setUnidades(resolverUnidades(dto.perfil(), dto.unidadeIds()));
        usuarioRepository.save(usuario);

        UsuarioResponseDTO resposta = usuarioMapper.toResponse(usuario);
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
        validarPerfil(dto.perfil());
        if (isProprio(id) && dto.perfil() != usuario.getPerfil()) {
            throw new NegocioException("ALTERAR_PROPRIO_PERFIL", "Você não pode alterar o seu próprio perfil.");
        }

        UsuarioResponseDTO antes = usuarioMapper.toResponse(usuario);
        usuario.setNome(dto.nome().trim());
        usuario.setEmail(email);
        usuario.setPerfil(dto.perfil());
        usuario.setUnidades(resolverUnidades(dto.perfil(), dto.unidadeIds()));
        if (dto.senha() != null && !dto.senha().isBlank()) {
            usuario.setSenhaHash(passwordEncoder.encode(dto.senha()));
        }
        usuarioRepository.saveAndFlush(usuario);

        UsuarioResponseDTO depois = usuarioMapper.toResponse(usuario);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public UsuarioResponseDTO alterarStatus(Long id, boolean ativo) {
        if (!ativo && isProprio(id)) {
            throw new NegocioException("INATIVAR_PROPRIO_USUARIO", "Você não pode inativar o seu próprio usuário.");
        }
        Usuario usuario = carregar(id);
        UsuarioResponseDTO antes = usuarioMapper.toResponse(usuario);
        usuario.setAtivo(ativo);
        usuarioRepository.saveAndFlush(usuario);

        UsuarioResponseDTO depois = usuarioMapper.toResponse(usuario);
        auditoria.registrar(ENTIDADE, id, ativo ? AcaoAuditoria.EDICAO : AcaoAuditoria.INATIVACAO, antes, depois);
        return depois;
    }

    // ------------------------------------------------------------------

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
