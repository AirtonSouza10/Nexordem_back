package com.nexordem.service;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.hub.EmpresaDaUnidade;
import com.nexordem.dto.AcessoEquipeRequestDTO;
import com.nexordem.dto.EquipeEventoDTO;
import com.nexordem.dto.EquipeEventoRequestDTO;
import com.nexordem.dto.UsuarioOpcaoDTO;
import com.nexordem.entidade.EquipeEvento;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.SessaoEvento;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.FuncaoEquipe;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.EquipeEventoRepository;
import com.nexordem.repository.PessoaRepository;
import com.nexordem.repository.SessaoEventoRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.utils.CpfUtils;

import lombok.RequiredArgsConstructor;

/**
 * Equipe do evento. As pessoas vem do cadastro unico (Pessoa): palestrantes e organizadores
 * nao sao duplicados. Organizador e check-in podem receber acesso ao sistema.
 */
@Service
@RequiredArgsConstructor
public class EquipeEventoService {

    private static final String ENTIDADE = "EquipeEvento";
    private static final Set<FuncaoEquipe> COM_ACESSO = EnumSet.of(FuncaoEquipe.ORGANIZADOR, FuncaoEquipe.CHECKIN);

    private final EquipeEventoRepository repository;
    private final EmpresaDaUnidade empresaDaUnidade;
    private final SessaoEventoRepository sessaoRepository;
    private final PessoaRepository pessoaRepository;
    private final UsuarioRepository usuarioRepository;
    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final AuditoriaService auditoria;
    private final ArquivoService arquivos;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public List<EquipeEventoDTO> listar(Long eventoId) {
        acesso.exigirCheckin(eventoService.carregar(eventoId));
        return repository.listarDoEvento(eventoId).stream().map(EquipeEventoService::toDTO).toList();
    }

    @Transactional
    public EquipeEventoDTO adicionar(Long eventoId, EquipeEventoRequestDTO dto) {
        Evento evento = editavel(eventoId);
        EquipeEvento m = new EquipeEvento();
        m.setEvento(evento);
        preencher(m, dto);
        repository.save(m);
        EquipeEventoDTO resposta = toDTO(m);
        auditoria.registrar(ENTIDADE, m.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public EquipeEventoDTO atualizar(Long eventoId, Long id, EquipeEventoRequestDTO dto) {
        editavel(eventoId);
        EquipeEvento m = carregar(eventoId, id);
        EquipeEventoDTO antes = toDTO(m);
        preencher(m, dto);
        if (!COM_ACESSO.contains(m.getFuncao())) {
            m.setUsuario(null);
        }
        repository.saveAndFlush(m);
        EquipeEventoDTO depois = toDTO(m);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public void remover(Long eventoId, Long id) {
        editavel(eventoId);
        EquipeEvento m = carregar(eventoId, id);
        EquipeEventoDTO antes = toDTO(m);
        repository.delete(m);
        repository.flush();
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    @Transactional
    public EquipeEventoDTO enviarFoto(Long eventoId, Long id, MultipartFile arquivo) {
        editavel(eventoId);
        EquipeEvento m = carregar(eventoId, id);
        m.setFoto(arquivos.receber(arquivo, TipoUpload.IMAGEM, true));
        repository.saveAndFlush(m);
        return toDTO(m);
    }

    @Transactional
    public EquipeEventoDTO removerFoto(Long eventoId, Long id) {
        editavel(eventoId);
        EquipeEvento m = carregar(eventoId, id);
        m.setFoto(null);
        repository.saveAndFlush(m);
        return toDTO(m);
    }

    /**
     * Liga um usuario a um organizador/check-in. Com usuarioId usa um usuario existente; com e-mail e senha
     * cria um usuario EQUIPE_EVENTO (que so ve os eventos em que esta na equipe). Vazio remove o acesso.
     */
    @Transactional
    public EquipeEventoDTO definirAcesso(Long eventoId, Long id, AcessoEquipeRequestDTO dto) {
        editavel(eventoId);
        EquipeEvento m = carregar(eventoId, id);
        if (!COM_ACESSO.contains(m.getFuncao())) {
            throw new NegocioException("FUNCAO_SEM_ACESSO", "Só organizadores e equipe de check-in recebem acesso.");
        }
        EquipeEventoDTO antes = toDTO(m);
        Usuario usuario;
        if (dto.usuarioId() != null) {
            usuario = usuarioRepository.findById(dto.usuarioId())
                    .filter(Usuario::isAtivo)
                    .filter(u -> u.getPerfil() != Perfil.ADMIN_MASTER)
                    .filter(u -> u.getEmpresa() != null
                            && u.getEmpresa().getId().equals(empresaDaUnidade.id(m.getEvento().getUnidade().getId())))
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", dto.usuarioId()));
        } else if (dto.email() != null && !dto.email().isBlank()) {
            String email = dto.email().trim().toLowerCase();
            if (usuarioRepository.existsByEmailIgnoreCase(email)) {
                throw new NegocioException("EMAIL_DUPLICADO",
                        "Já existe um usuário com este e-mail. Escolha-o na lista de usuários.");
            }
            if (dto.senha() == null || dto.senha().isBlank()) {
                throw new NegocioException("SENHA_OBRIGATORIA", "Informe a senha do novo usuário.");
            }
            usuario = new Usuario();
            usuario.setNome(m.getPessoa().getNomeCompleto());
            usuario.setEmail(email);
            usuario.setSenhaHash(passwordEncoder.encode(dto.senha()));
            usuario.setPerfil(Perfil.EQUIPE_EVENTO);
            usuario.setEmpresa(empresaDaUnidade.referencia(m.getEvento().getUnidade().getId()));
            usuarioRepository.save(usuario);
            auditoria.registrar("Usuario", usuario.getId(), AcaoAuditoria.CRIACAO, null,
                    new UsuarioOpcaoDTO(usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getPerfil()));
        } else {
            usuario = null;
        }
        m.setUsuario(usuario);
        repository.saveAndFlush(m);
        EquipeEventoDTO depois = toDTO(m);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    /** Usuarios ativos para ligar a um organizador/check-in (busca por nome ou e-mail). */
    @Transactional(readOnly = true)
    public List<UsuarioOpcaoDTO> usuariosParaAcesso(Long eventoId, String termo) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirGestao(evento);
        Long empresaId = empresaDaUnidade.id(evento.getUnidade().getId());
        // so usuarios ativos da empresa do evento (o master, sem empresa, nunca aparece)
        Specification<Usuario> spec = (root, query, cb) -> cb.and(cb.isTrue(root.get("ativo")),
                cb.equal(root.get("empresa").get("id"), empresaId));
        if (termo != null && !termo.isBlank()) {
            String t = "%" + termo.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(cb.like(cb.lower(root.get("nome")), t),
                    cb.like(cb.lower(root.get("email")), t)));
        }
        return usuarioRepository.findAll(spec, PageRequest.of(0, 20, Sort.by("nome"))).stream()
                .map(u -> new UsuarioOpcaoDTO(u.getId(), u.getNome(), u.getEmail(), u.getPerfil())).toList();
    }

    // ------------------------------------------------------------------

    private Evento editavel(Long eventoId) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirGestao(evento);
        if (evento.getStatus().isEncerrado()) {
            throw new NegocioException("EVENTO_ENCERRADO",
                    "A equipe de eventos finalizados ou cancelados não pode ser alterada.");
        }
        return evento;
    }

    private EquipeEvento carregar(Long eventoId, Long id) {
        return repository.findById(id).filter(m -> m.getEvento().getId().equals(eventoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Integrante da equipe", id));
    }

    private void preencher(EquipeEvento m, EquipeEventoRequestDTO dto) {
        Long eventoId = m.getEvento().getId();
        Pessoa pessoa = pessoaRepository
                .findByIdAndEmpresaId(dto.pessoaId(), empresaDaUnidade.id(m.getEvento().getUnidade().getId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pessoa", dto.pessoaId()));
        if (!pessoa.isAtivo()) {
            throw new NegocioException("PESSOA_INATIVA", "O cadastro desta pessoa está inativo.");
        }
        SessaoEvento sessao = null;
        if (dto.sessaoId() != null) {
            sessao = sessaoRepository.findById(dto.sessaoId()).filter(s -> s.getEvento().getId().equals(eventoId))
                    .orElseThrow(() -> new NegocioException("SESSAO_INVALIDA", "A sessão não pertence a este evento."));
        }
        String descricao = dto.funcaoDescricao() == null || dto.funcaoDescricao().isBlank() ? null
                : dto.funcaoDescricao().trim();
        if (dto.funcao() == FuncaoEquipe.OUTRO && descricao == null) {
            throw new NegocioException("FUNCAO_DESCRICAO_OBRIGATORIA", "Descreva a função.");
        }
        if (repository.existeDuplicado(eventoId, pessoa.getId(), dto.funcao(), sessao == null ? null : sessao.getId(),
                m.getId())) {
            throw new NegocioException("EQUIPE_DUPLICADA", "Esta pessoa já tem esta função no evento"
                    + (sessao == null ? "." : " nesta sessão."));
        }
        m.setPessoa(pessoa);
        m.setSessao(sessao);
        m.setFuncao(dto.funcao());
        m.setFuncaoDescricao(dto.funcao() == FuncaoEquipe.OUTRO ? descricao : null);
        m.setMiniCurriculo(dto.miniCurriculo() == null || dto.miniCurriculo().isBlank() ? null
                : dto.miniCurriculo().trim());
        m.setExibirNaPaginaPublica(!Boolean.FALSE.equals(dto.exibirNaPaginaPublica()));
        m.setOrdem(dto.ordem() == null ? m.getOrdem() : dto.ordem());
    }

    static EquipeEventoDTO toDTO(EquipeEvento m) {
        Pessoa p = m.getPessoa();
        Usuario u = m.getUsuario();
        return new EquipeEventoDTO(m.getId(), m.getEvento().getId(), p.getId(), p.getNomeCompleto(),
                p.getTipo().getNome(), p.getOabNumero(), p.getOabUf(), CpfUtils.mascarar(p.getCpf()), p.getEmail(),
                m.getSessao() == null ? null : m.getSessao().getId(),
                m.getSessao() == null ? null : m.getSessao().getTitulo(), m.getFuncao(), m.getFuncaoDescricao(),
                m.getMiniCurriculo(), ArquivoService.urlPublica(m.getFoto()), m.isExibirNaPaginaPublica(),
                u == null ? null : u.getId(), u == null ? null : u.getNome(), u == null ? null : u.getEmail(),
                m.getOrdem());
    }
}
