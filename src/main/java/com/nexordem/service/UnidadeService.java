package com.nexordem.service;

import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.UnidadeRequestDTO;
import com.nexordem.dto.UnidadeResponseDTO;
import com.nexordem.entidade.Empresa;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mapper.UnidadeMapper;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.security.EscopoUnidadeService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UnidadeService {

    private static final String ENTIDADE = "Unidade";

    private final UnidadeRepository unidadeRepository;
    private final UnidadeMapper unidadeMapper;
    private final EscopoUnidadeService escopo;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public Page<UnidadeResponseDTO> listar(String nome, TipoUnidade tipo, Boolean ativo, Long unidadePaiId,
            Pageable pageable) {
        Specification<Unidade> spec = (root, query, cb) -> cb.conjunction();
        if (nome != null && !nome.isBlank()) {
            String termo = "%" + nome.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(cb.like(cb.lower(root.get("nome")), termo),
                    cb.like(cb.lower(root.get("cidade")), termo)));
        }
        if (tipo != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("tipo"), tipo));
        }
        if (ativo != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("ativo"), ativo));
        }
        if (unidadePaiId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("unidadePai").get("id"), unidadePaiId));
        }
        var permitidas = escopo.unidadesPermitidas();
        if (permitidas.isPresent()) {
            Set<Long> ids = permitidas.get();
            if (ids.isEmpty()) {
                return Page.empty(pageable);
            }
            spec = spec.and((root, query, cb) -> root.get("id").in(ids));
        }
        return unidadeRepository.findAll(spec, pageable).map(unidadeMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public UnidadeResponseDTO buscar(Long id) {
        Unidade unidade = carregar(id);
        escopo.verificarAcesso(unidade.getId());
        return unidadeMapper.toResponse(unidade);
    }

    @Transactional
    public UnidadeResponseDTO criar(UnidadeRequestDTO dto) {
        Unidade pai = validarHierarquia(dto, null);
        verificarPodeGerenciar(dto.tipo(), pai);
        validarNomeUnico(dto, null);

        Unidade unidade = new Unidade();
        unidade.setEmpresa(pai != null ? pai.getEmpresa() : empresaDoUsuarioLogado());
        preencher(unidade, dto, pai);
        unidadeRepository.save(unidade);

        UnidadeResponseDTO resposta = unidadeMapper.toResponse(unidade);
        auditoria.registrar(ENTIDADE, unidade.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public UnidadeResponseDTO atualizar(Long id, UnidadeRequestDTO dto) {
        Unidade unidade = carregar(id);
        escopo.verificarAcesso(unidade.getId());
        verificarPodeGerenciar(unidade.getTipo(), unidade.getUnidadePai());
        Unidade pai = validarHierarquia(dto, unidade);
        verificarPodeGerenciar(dto.tipo(), pai);
        validarNomeUnico(dto, id);

        UnidadeResponseDTO antes = unidadeMapper.toResponse(unidade);
        preencher(unidade, dto, pai);
        unidadeRepository.saveAndFlush(unidade);

        UnidadeResponseDTO depois = unidadeMapper.toResponse(unidade);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public UnidadeResponseDTO alterarStatus(Long id, boolean ativo) {
        Unidade unidade = carregar(id);
        escopo.verificarAcesso(unidade.getId());
        verificarPodeGerenciar(unidade.getTipo(), unidade.getUnidadePai());

        if (!ativo && unidade.getTipo() == TipoUnidade.SEDE) {
            boolean temSubsecaoAtiva = unidadeRepository
                    .count((root, q, cb) -> cb.and(cb.equal(root.get("unidadePai").get("id"), id),
                            cb.isTrue(root.get("ativo")))) > 0;
            if (temSubsecaoAtiva) {
                throw new NegocioException("SEDE_COM_SUBSECOES", "Inative as subseções antes de inativar a sede.");
            }
        }
        if (ativo && unidade.getUnidadePai() != null && !unidade.getUnidadePai().isAtivo()) {
            throw new NegocioException("UNIDADE_PAI_INATIVA", "Reative a sede antes de reativar esta subseção.");
        }

        UnidadeResponseDTO antes = unidadeMapper.toResponse(unidade);
        unidade.setAtivo(ativo);
        unidadeRepository.saveAndFlush(unidade);

        UnidadeResponseDTO depois = unidadeMapper.toResponse(unidade);
        auditoria.registrar(ENTIDADE, id, ativo ? AcaoAuditoria.EDICAO : AcaoAuditoria.INATIVACAO, antes, depois);
        return depois;
    }

    // ------------------------------------------------------------------

    private Empresa empresaDoUsuarioLogado() {
        var empresa = escopo.usuarioLogado().getEmpresa();
        if (empresa == null) {
            throw new AcessoNegadoException("Somente usuários de uma empresa cadastram unidades.");
        }
        return empresa;
    }

    private Unidade carregar(Long id) {
        return unidadeRepository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", id));
    }

    /**
     * SUPER_ADMIN gerencia as unidades da empresa dele. GESTOR so gerencia subsecoes ligadas a uma sede da qual e
     * gestor.
     */
    private void verificarPodeGerenciar(TipoUnidade tipo, Unidade pai) {
        if (escopo.isSuperAdmin()) {
            return;
        }
        boolean permitido = tipo == TipoUnidade.SUBSECAO && pai != null && escopo.isGestorDaSede(pai.getId());
        if (!permitido) {
            throw new AcessoNegadoException(
                    "Somente o administrador ou o gestor da sede pode cadastrar ou alterar esta unidade.");
        }
    }

    private Unidade validarHierarquia(UnidadeRequestDTO dto, Unidade atual) {
        if (dto.tipo() == TipoUnidade.SEDE) {
            if (dto.unidadePaiId() != null) {
                throw new NegocioException("SEDE_COM_PAI", "Uma sede não pode ter unidade pai.");
            }
            return null;
        }
        if (dto.unidadePaiId() == null) {
            throw new NegocioException("SUBSECAO_SEM_PAI", "Informe a sede à qual a subseção pertence.");
        }
        if (atual != null && dto.unidadePaiId().equals(atual.getId())) {
            throw new NegocioException("PAI_INVALIDO", "Uma unidade não pode ser pai de si mesma.");
        }
        Unidade pai = carregar(dto.unidadePaiId());
        escopo.verificarAcesso(pai.getId()); // a sede precisa ser da empresa (e do escopo) de quem cadastra
        if (pai.getTipo() != TipoUnidade.SEDE) {
            throw new NegocioException("PAI_INVALIDO", "A unidade pai deve ser uma sede.");
        }
        if (!pai.isAtivo()) {
            throw new NegocioException("PAI_INATIVO", "A sede informada está inativa.");
        }
        if (atual != null && atual.getTipo() == TipoUnidade.SEDE && dto.tipo() == TipoUnidade.SUBSECAO
                && unidadeRepository.count((root, q, cb) -> cb.equal(root.get("unidadePai").get("id"), atual.getId())) > 0) {
            throw new NegocioException("SEDE_COM_SUBSECOES", "Esta sede possui subseções e não pode virar subseção.");
        }
        return pai;
    }

    private void validarNomeUnico(UnidadeRequestDTO dto, Long id) {
        String nome = dto.nome().trim();
        Long empresaId = escopo.exigirEmpresaId();
        boolean existe = id == null
                ? unidadeRepository.existsByEmpresaIdAndNomeIgnoreCaseAndTipo(empresaId, nome, dto.tipo())
                : unidadeRepository.existsByEmpresaIdAndNomeIgnoreCaseAndTipoAndIdNot(empresaId, nome, dto.tipo(), id);
        if (existe) {
            throw new NegocioException("UNIDADE_DUPLICADA", "Já existe uma unidade com este nome e tipo.");
        }
    }

    private void preencher(Unidade unidade, UnidadeRequestDTO dto, Unidade pai) {
        unidade.setNome(dto.nome().trim());
        unidade.setTipo(dto.tipo());
        unidade.setCidade(dto.cidade() == null || dto.cidade().isBlank() ? null : dto.cidade().trim());
        unidade.setUf(dto.uf() == null || dto.uf().isBlank() ? "DF" : dto.uf().toUpperCase());
        unidade.setUnidadePai(pai);
    }
}
