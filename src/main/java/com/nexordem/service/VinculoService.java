package com.nexordem.service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.AprovacaoDTO;
import com.nexordem.dto.VinculoRequestDTO;
import com.nexordem.dto.VinculoResponseDTO;
import com.nexordem.dto.VinculoUpdateDTO;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.VinculoComissao;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.OrigemVinculo;
import com.nexordem.enumerator.StatusContato;
import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mapper.PessoaMapper;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.repository.VinculoComissaoRepository;
import com.nexordem.security.UsuarioLogadoUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class VinculoService {

    private static final String ENTIDADE = "VinculoComissao";
    private static final Set<StatusVinculo> ENCERRADOS = EnumSet.of(StatusVinculo.INATIVO, StatusVinculo.REJEITADO);

    /** Grupos usados nas abas do detalhe da comissao. */
    public enum Grupo {
        DIRETORIA(Cargo.DIRETORIA),
        MEMBROS(EnumSet.of(Cargo.MEMBRO)),
        ESTUDANTES_OUVINTES(EnumSet.of(Cargo.ESTUDANTE, Cargo.OUVINTE));

        final Set<Cargo> cargos;

        Grupo(Set<Cargo> cargos) {
            this.cargos = cargos;
        }
    }

    private final VinculoComissaoRepository vinculoRepository;
    private final UsuarioRepository usuarioRepository;
    private final ComissaoService comissaoService;
    private final PessoaService pessoaService;
    private final PessoaMapper mapper;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public Page<VinculoResponseDTO> listar(Long comissaoId, StatusVinculo status, Grupo grupo, String termo,
            Pageable pageable) {
        comissaoService.carregarComAcesso(comissaoId);
        Specification<VinculoComissao> spec = (root, query, cb) -> cb.equal(root.get("comissao").get("id"), comissaoId);
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        } else {
            spec = spec.and((root, query, cb) -> cb.not(root.get("status").in(ENCERRADOS)));
        }
        if (grupo != null) {
            spec = spec.and((root, query, cb) -> root.get("cargo").in(grupo.cargos));
        }
        if (termo != null && !termo.isBlank()) {
            String t = "%" + termo.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.like(cb.lower(root.get("pessoa").get("nomeCompleto")), t));
        }
        return vinculoRepository.findAll(spec, pageable).map(mapper::toVinculo);
    }

    /** Inclusao manual pelo gestor: o vinculo ja nasce APROVADO. */
    @Transactional
    public VinculoResponseDTO adicionar(Long comissaoId, VinculoRequestDTO dto) {
        Comissao comissao = comissaoService.carregarComAcesso(comissaoId);
        if (!comissao.isAtivo()) {
            throw new NegocioException("COMISSAO_INATIVA", "A comissão está inativa.");
        }
        Pessoa pessoa = pessoaService.carregar(dto.pessoaId());
        if (!pessoa.isAtivo()) {
            throw new NegocioException("PESSOA_INATIVA", "O cadastro desta pessoa está inativo.");
        }
        RegrasCargo.validar(pessoa, dto.cargo());

        VinculoComissao vinculo = vinculoRepository.findByPessoaIdAndComissaoId(pessoa.getId(), comissaoId)
                .orElse(null);
        VinculoResponseDTO antes = null;
        if (vinculo != null) {
            if (!ENCERRADOS.contains(vinculo.getStatus())) {
                throw new NegocioException("PESSOA_JA_NA_COMISSAO", "Esta pessoa já faz parte da comissão.");
            }
            antes = mapper.toVinculo(vinculo); // reaproveita vinculo antigo (inativo/rejeitado)
        } else {
            vinculo = new VinculoComissao();
            vinculo.setPessoa(pessoa);
            vinculo.setComissao(comissao);
            vinculo.setDataInscricao(LocalDateTime.now());
        }
        validarDiretoriaUnica(comissaoId, dto.cargo(), vinculo.getId());

        vinculo.setCargo(dto.cargo());
        vinculo.setStatus(StatusVinculo.APROVADO);
        vinculo.setOrigem(OrigemVinculo.MANUAL);
        vinculo.setDataAprovacao(LocalDateTime.now());
        vinculo.setAprovadoPor(usuarioRepository.getReferenceById(UsuarioLogadoUtil.getUsuarioLogado().getId()));
        vinculo.setStatusContato(dto.statusContato() == null ? StatusContato.SEM_MARCACAO : dto.statusContato());
        vinculo.setObservacoes(texto(dto.observacoes()));
        vinculoRepository.saveAndFlush(vinculo);
        comissaoService.recalcularStatus(comissao);

        VinculoResponseDTO resposta = mapper.toVinculo(vinculo);
        auditoria.registrar(ENTIDADE, vinculo.getId(), antes == null ? AcaoAuditoria.CRIACAO : AcaoAuditoria.EDICAO,
                antes, resposta);
        return resposta;
    }

    @Transactional
    public VinculoResponseDTO atualizar(Long id, VinculoUpdateDTO dto) {
        VinculoComissao vinculo = carregarComAcesso(id);
        if (ENCERRADOS.contains(vinculo.getStatus())) {
            throw new NegocioException("VINCULO_ENCERRADO", "Este vínculo está inativo ou rejeitado.");
        }
        RegrasCargo.validar(vinculo.getPessoa(), dto.cargo());
        if (vinculo.getStatus() == StatusVinculo.APROVADO) {
            validarDiretoriaUnica(vinculo.getComissao().getId(), dto.cargo(), id);
        }
        VinculoResponseDTO antes = mapper.toVinculo(vinculo);
        vinculo.setCargo(dto.cargo());
        if (dto.statusContato() != null) {
            vinculo.setStatusContato(dto.statusContato());
        }
        vinculo.setObservacoes(texto(dto.observacoes()));
        vinculoRepository.saveAndFlush(vinculo);
        comissaoService.recalcularStatus(vinculo.getComissao());

        VinculoResponseDTO depois = mapper.toVinculo(vinculo);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    /** Remove o integrante da comissao (soft delete: status INATIVO). */
    @Transactional
    public void remover(Long id) {
        VinculoComissao vinculo = carregarComAcesso(id);
        if (vinculo.getStatus() == StatusVinculo.INATIVO) {
            return;
        }
        VinculoResponseDTO antes = mapper.toVinculo(vinculo);
        vinculo.setStatus(StatusVinculo.INATIVO);
        vinculoRepository.saveAndFlush(vinculo);
        comissaoService.recalcularStatus(vinculo.getComissao());
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.INATIVACAO, antes, mapper.toVinculo(vinculo));
    }

    /** Aprova uma inscricao PENDENTE, opcionalmente ajustando o cargo pedido. */
    @Transactional
    public VinculoResponseDTO aprovar(Long id, AprovacaoDTO dto) {
        VinculoComissao vinculo = carregarPendente(id);
        if (!vinculo.getComissao().isAtivo()) {
            throw new NegocioException("COMISSAO_INATIVA", "A comissão está inativa.");
        }
        if (!vinculo.getPessoa().isAtivo()) {
            throw new NegocioException("PESSOA_INATIVA", "O cadastro desta pessoa está inativo.");
        }
        Cargo cargo = dto != null && dto.cargo() != null ? dto.cargo() : vinculo.getCargo();
        RegrasCargo.validar(vinculo.getPessoa(), cargo);
        validarDiretoriaUnica(vinculo.getComissao().getId(), cargo, id);

        VinculoResponseDTO antes = mapper.toVinculo(vinculo);
        vinculo.setCargo(cargo);
        vinculo.setStatus(StatusVinculo.APROVADO);
        vinculo.setDataAprovacao(LocalDateTime.now());
        vinculo.setAprovadoPor(usuarioRepository.getReferenceById(UsuarioLogadoUtil.getUsuarioLogado().getId()));
        if (dto != null && dto.statusContato() != null) {
            vinculo.setStatusContato(dto.statusContato());
        }
        if (dto != null && texto(dto.observacoes()) != null) {
            vinculo.setObservacoes(texto(dto.observacoes()));
        }
        vinculoRepository.saveAndFlush(vinculo);
        comissaoService.recalcularStatus(vinculo.getComissao());

        VinculoResponseDTO depois = mapper.toVinculo(vinculo);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.APROVACAO, antes, depois);
        return depois;
    }

    @Transactional
    public VinculoResponseDTO rejeitar(Long id, String motivo) {
        VinculoComissao vinculo = carregarPendente(id);
        VinculoResponseDTO antes = mapper.toVinculo(vinculo);
        vinculo.setStatus(StatusVinculo.REJEITADO);
        if (texto(motivo) != null) {
            String nota = "Motivo da rejeição: " + motivo.trim();
            vinculo.setObservacoes(vinculo.getObservacoes() == null ? nota : vinculo.getObservacoes() + " | " + nota);
        }
        vinculoRepository.saveAndFlush(vinculo);
        VinculoResponseDTO depois = mapper.toVinculo(vinculo);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.REJEICAO, antes, depois);
        return depois;
    }

    // ------------------------------------------------------------------

    private VinculoComissao carregarPendente(Long id) {
        VinculoComissao vinculo = carregarComAcesso(id);
        if (vinculo.getStatus() != StatusVinculo.PENDENTE) {
            throw new NegocioException("INSCRICAO_NAO_PENDENTE", "Esta inscrição não está mais pendente.");
        }
        return vinculo;
    }

    VinculoComissao carregarComAcesso(Long id) {
        VinculoComissao vinculo = vinculoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Vínculo", id));
        comissaoService.carregarComAcesso(vinculo.getComissao().getId());
        return vinculo;
    }

    void validarDiretoriaUnica(Long comissaoId, Cargo cargo, Long vinculoId) {
        if (!cargo.isDiretoria()) {
            return;
        }
        boolean ocupado = vinculoId == null
                ? vinculoRepository.existsByComissaoIdAndCargoAndStatus(comissaoId, cargo, StatusVinculo.APROVADO)
                : vinculoRepository.existsByComissaoIdAndCargoAndStatusAndIdNot(comissaoId, cargo,
                        StatusVinculo.APROVADO, vinculoId);
        if (ocupado) {
            throw new NegocioException("CARGO_OCUPADO",
                    "Este cargo de diretoria já está ocupado nesta comissão. Altere ou remova o atual ocupante antes.");
        }
    }

    private static String texto(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
