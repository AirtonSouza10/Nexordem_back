package com.nexordem.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.CategoriaParticipanteDTO;
import com.nexordem.dto.CategoriaParticipanteRequestDTO;
import com.nexordem.entidade.CategoriaParticipante;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.CategoriaParticipanteRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.utils.TextoUtils;

import lombok.RequiredArgsConstructor;

/** Categorias de participante dos eventos (cadastro de cada empresa, mantido pelo administrador dela). */
@Service
@RequiredArgsConstructor
public class CategoriaParticipanteService {

    private static final String ENTIDADE = "CategoriaParticipante";

    private final CategoriaParticipanteRepository repository;
    private final AuditoriaService auditoria;
    private final EscopoUnidadeService escopo;

    @Transactional(readOnly = true)
    public List<CategoriaParticipanteDTO> listar(Boolean ativo) {
        return listar(escopo.exigirEmpresaId(), ativo);
    }

    /** Categorias de uma empresa (usado tambem nas telas publicas do evento). */
    @Transactional(readOnly = true)
    public List<CategoriaParticipanteDTO> listar(Long empresaId, Boolean ativo) {
        List<CategoriaParticipante> lista = Boolean.TRUE.equals(ativo)
                ? repository.findByEmpresaIdAndAtivoTrueOrderByOrdemAscNomeAsc(empresaId)
                : repository.findByEmpresaIdOrderByOrdemAscNomeAsc(empresaId);
        return lista.stream().filter(c -> ativo == null || c.isAtivo() == ativo).map(CategoriaParticipanteService::toDTO)
                .toList();
    }

    @Transactional
    public CategoriaParticipanteDTO criar(CategoriaParticipanteRequestDTO dto) {
        Long empresaId = escopo.exigirEmpresaId();
        String nome = nome(dto.nome());
        if (repository.existsByEmpresaIdAndNomeIgnoreCase(empresaId, nome)) {
            throw new NegocioException("CATEGORIA_DUPLICADA", "Já existe uma categoria com este nome.");
        }
        String codigo = dto.codigo() == null || dto.codigo().isBlank() ? gerarCodigo(empresaId, nome) : dto.codigo();
        if (repository.existsByEmpresaIdAndCodigo(empresaId, codigo)) {
            throw new NegocioException("CATEGORIA_DUPLICADA", "Já existe uma categoria com este código.");
        }
        CategoriaParticipante c = new CategoriaParticipante();
        c.setEmpresaId(empresaId);
        c.setCodigo(codigo);
        preencher(c, dto, nome);
        repository.saveAndFlush(c);
        CategoriaParticipanteDTO resposta = toDTO(c);
        auditoria.registrar(ENTIDADE, c.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public CategoriaParticipanteDTO atualizar(Long id, CategoriaParticipanteRequestDTO dto) {
        CategoriaParticipante c = carregar(escopo.exigirEmpresaId(), id);
        String nome = nome(dto.nome());
        if (repository.existsByEmpresaIdAndNomeIgnoreCaseAndIdNot(c.getEmpresaId(), nome, id)) {
            throw new NegocioException("CATEGORIA_DUPLICADA", "Já existe uma categoria com este nome.");
        }
        CategoriaParticipanteDTO antes = toDTO(c);
        preencher(c, dto, nome);
        repository.saveAndFlush(c);
        CategoriaParticipanteDTO depois = toDTO(c);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public CategoriaParticipanteDTO alterarStatus(Long id, boolean ativo) {
        CategoriaParticipante c = carregar(escopo.exigirEmpresaId(), id);
        CategoriaParticipanteDTO antes = toDTO(c);
        c.setAtivo(ativo);
        repository.saveAndFlush(c);
        CategoriaParticipanteDTO depois = toDTO(c);
        auditoria.registrar(ENTIDADE, id, ativo ? AcaoAuditoria.EDICAO : AcaoAuditoria.INATIVACAO, antes, depois);
        return depois;
    }

    /** Categoria da empresa informada; a de outra empresa e tratada como inexistente. */
    public CategoriaParticipante carregar(Long empresaId, Long id) {
        return repository.findByIdAndEmpresaId(id, empresaId).orElseThrow(() -> new RecursoNaoEncontradoException("Categoria", id));
    }

    /** Categoria escolhida numa inscricao ou regra: precisa estar ativa. */
    public CategoriaParticipante ativa(Long empresaId, Long id) {
        CategoriaParticipante c = carregar(empresaId, id);
        if (!c.isAtivo()) {
            throw new NegocioException("CATEGORIA_INATIVA", "A categoria \"" + c.getNome() + "\" está inativa.");
        }
        return c;
    }

    // ------------------------------------------------------------------

    private static void preencher(CategoriaParticipante c, CategoriaParticipanteRequestDTO dto, String nome) {
        c.setNome(nome);
        c.setDescricao(dto.descricao() == null || dto.descricao().isBlank() ? null : dto.descricao().trim());
        c.setExigeComprovante(Boolean.TRUE.equals(dto.exigeComprovante()));
        if (dto.ordem() != null) {
            c.setOrdem(dto.ordem());
        }
    }

    private static String nome(String nome) {
        return nome.trim().replaceAll("\\s+", " ");
    }

    private String gerarCodigo(Long empresaId, String nome) {
        String base = TextoUtils.normalizar(nome).toUpperCase().replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
        base = base.isEmpty() || !Character.isLetter(base.charAt(0)) ? "CAT_" + base : base;
        base = base.substring(0, Math.min(base.length(), 26));
        String codigo = base;
        for (int i = 2; repository.existsByEmpresaIdAndCodigo(empresaId, codigo); i++) {
            codigo = base + "_" + i;
        }
        return codigo;
    }

    public static CategoriaParticipanteDTO toDTO(CategoriaParticipante c) {
        return new CategoriaParticipanteDTO(c.getId(), c.getCodigo(), c.getNome(), c.getDescricao(),
                c.isExigeComprovante(), c.isAtivo(), c.getOrdem());
    }
}
