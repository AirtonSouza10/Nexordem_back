package com.nexordem.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.TipoPessoaDTO;
import com.nexordem.dto.TipoPessoaRequestDTO;
import com.nexordem.entidade.TipoPessoa;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.Cargo;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.TipoPessoaRepository;
import com.nexordem.utils.TextoUtils;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TipoPessoaService {

    private static final String ENTIDADE = "TipoPessoa";

    private final TipoPessoaRepository repository;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public List<TipoPessoaDTO> listar(Boolean ativo) {
        return repository.findAllByOrderByOrdemAscNomeAsc().stream()
                .filter(t -> ativo == null || t.isAtivo() == ativo)
                .map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<TipoPessoaDTO> publicos() {
        // Formulario publico: sem a contagem de pessoas
        return repository.findByAtivoTrueAndPublicoTrueOrderByOrdemAscNomeAsc().stream()
                .map(t -> new TipoPessoaDTO(t.getId(), t.getCodigo(), t.getNome(), t.getCargoPadrao(),
                        t.isPermiteDiretoria(), t.isPublico(), t.isSistema(), t.isAtivo(), t.exigeOab(),
                        t.cargosPermitidos(), 0))
                .toList();
    }

    @Transactional
    public TipoPessoaDTO criar(TipoPessoaRequestDTO dto) {
        String nome = nome(dto.nome());
        if (repository.existsByNomeIgnoreCase(nome)) {
            throw new NegocioException("TIPO_DUPLICADO", "Já existe um tipo com este nome.");
        }
        validarRegra(dto);
        TipoPessoa tipo = TipoPessoa.novo(gerarCodigo(nome), nome, dto.cargoPadrao(), dto.permiteDiretoria());
        tipo.setPublico(dto.publico());
        repository.saveAndFlush(tipo);
        TipoPessoaDTO resposta = toDto(tipo);
        auditoria.registrar(ENTIDADE, tipo.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public TipoPessoaDTO atualizar(Long id, TipoPessoaRequestDTO dto) {
        TipoPessoa tipo = carregar(id);
        String nome = nome(dto.nome());
        if (repository.existsByNomeIgnoreCaseAndIdNot(nome, id)) {
            throw new NegocioException("TIPO_DUPLICADO", "Já existe um tipo com este nome.");
        }
        validarRegra(dto);
        boolean mudaRegra = tipo.getCargoPadrao() != dto.cargoPadrao() || tipo.isPermiteDiretoria() != dto.permiteDiretoria();
        if (mudaRegra && tipo.isSistema()) {
            throw new NegocioException("TIPO_DO_SISTEMA", "As regras dos tipos padrão não podem ser alteradas.");
        }
        if (mudaRegra && repository.contarPessoas(id) > 0) {
            throw new NegocioException("TIPO_EM_USO",
                    "Já existem pessoas com este tipo: só é possível alterar o nome e a exibição no formulário.");
        }
        TipoPessoaDTO antes = toDto(tipo);
        tipo.setNome(nome);
        tipo.setCargoPadrao(dto.cargoPadrao());
        tipo.setPermiteDiretoria(dto.permiteDiretoria());
        tipo.setPublico(dto.publico());
        repository.saveAndFlush(tipo);
        TipoPessoaDTO depois = toDto(tipo);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public TipoPessoaDTO alterarStatus(Long id, boolean ativo) {
        TipoPessoa tipo = carregar(id);
        if (!ativo && tipo.isSistema()) {
            throw new NegocioException("TIPO_DO_SISTEMA", "Os tipos padrão não podem ser inativados.");
        }
        TipoPessoaDTO antes = toDto(tipo);
        tipo.setAtivo(ativo);
        repository.saveAndFlush(tipo);
        TipoPessoaDTO depois = toDto(tipo);
        auditoria.registrar(ENTIDADE, id, ativo ? AcaoAuditoria.EDICAO : AcaoAuditoria.INATIVACAO, antes, depois);
        return depois;
    }

    /**
     * Tipo informado num cadastro. Tipo inativo so e aceito se a pessoa ja era desse tipo.
     */
    @Transactional(readOnly = true)
    public TipoPessoa paraCadastro(String codigo, TipoPessoa atual) {
        TipoPessoa tipo = repository.findByCodigo(codigo == null ? "" : codigo.trim().toUpperCase())
                .orElseThrow(() -> new NegocioException("TIPO_INVALIDO", "Tipo de pessoa inválido."));
        if (!tipo.isAtivo() && (atual == null || !atual.getId().equals(tipo.getId()))) {
            throw new NegocioException("TIPO_INVALIDO", "Este tipo de pessoa está inativo.");
        }
        return tipo;
    }

    /** Tipo escolhido no formulario publico: precisa estar ativo e liberado para o publico. */
    @Transactional(readOnly = true)
    public TipoPessoa paraFormulario(String codigo) {
        return repository.findByCodigo(codigo == null ? "" : codigo.trim().toUpperCase())
                .filter(t -> t.isAtivo() && t.isPublico())
                .orElseThrow(() -> new NegocioException("TIPO_INVALIDO", "Selecione um tipo de inscrição válido."));
    }

    // ------------------------------------------------------------------

    private TipoPessoa carregar(Long id) {
        return repository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Tipo de pessoa", id));
    }

    private static void validarRegra(TipoPessoaRequestDTO dto) {
        if (!TipoPessoa.CARGOS_PADRAO.contains(dto.cargoPadrao())) {
            throw new NegocioException("CARGO_PADRAO_INVALIDO", "O cargo padrão deve ser Membro, Estudante ou Ouvinte.");
        }
        if (dto.permiteDiretoria() && dto.cargoPadrao() != Cargo.MEMBRO) {
            throw new NegocioException("DIRETORIA_EXIGE_MEMBRO",
                    "Só tipos com cargo padrão Membro (com OAB) podem ocupar cargos de diretoria.");
        }
    }

    private static String nome(String nome) {
        return nome.trim().replaceAll("\\s+", " ");
    }

    private String gerarCodigo(String nome) {
        String base = TextoUtils.normalizar(nome).toUpperCase().replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
        base = base.isEmpty() ? "TIPO" : base.substring(0, Math.min(base.length(), 26));
        String codigo = base;
        for (int i = 2; repository.existsByCodigo(codigo); i++) {
            codigo = base + "_" + i;
        }
        return codigo;
    }

    private TipoPessoaDTO toDto(TipoPessoa t) {
        return new TipoPessoaDTO(t.getId(), t.getCodigo(), t.getNome(), t.getCargoPadrao(), t.isPermiteDiretoria(),
                t.isPublico(), t.isSistema(), t.isAtivo(), t.exigeOab(), t.cargosPermitidos(),
                t.getId() == null ? 0 : repository.contarPessoas(t.getId()));
    }
}
