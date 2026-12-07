package com.nexordem.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.ComissaoRequestDTO;
import com.nexordem.dto.ComissaoResponseDTO;
import com.nexordem.dto.ContagemComissaoDTO;
import com.nexordem.dto.StatusDiretoriaRequestDTO;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.StatusDiretoria;
import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.ComissaoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.VinculoComissaoRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.utils.TextoUtils;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ComissaoService {

    private static final String ENTIDADE = "Comissao";

    private final ComissaoRepository comissaoRepository;
    private final UnidadeRepository unidadeRepository;
    private final VinculoComissaoRepository vinculoRepository;
    private final EscopoUnidadeService escopo;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public Page<ComissaoResponseDTO> listar(Long unidadeId, String nome, StatusDiretoria statusDiretoria, Boolean ativo,
            Pageable pageable) {
        escopo.verificarAcesso(unidadeId);
        Specification<Comissao> spec = (root, query, cb) -> cb.equal(root.get("unidade").get("id"), unidadeId);
        if (nome != null && !nome.isBlank()) {
            String t = "%" + TextoUtils.normalizar(nome) + "%";
            spec = spec.and((root, query, cb) -> cb.like(root.get("nomeNormalizado"), t));
        }
        if (statusDiretoria != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("statusDiretoria"), statusDiretoria));
        }
        if (ativo != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("ativo"), ativo));
        }
        Page<Comissao> pagina = comissaoRepository.findAll(spec, pageable);
        Map<Long, ContagemComissaoDTO> contagens = contar(pagina.map(Comissao::getId).getContent());
        return pagina.map(c -> toResponse(c, contagens.getOrDefault(c.getId(), ContagemComissaoDTO.VAZIA)));
    }

    @Transactional(readOnly = true)
    public ComissaoResponseDTO buscar(Long id) {
        Comissao comissao = carregarComAcesso(id);
        return toResponse(comissao);
    }

    @Transactional
    public ComissaoResponseDTO criar(Long unidadeId, ComissaoRequestDTO dto) {
        escopo.verificarAcesso(unidadeId);
        Unidade unidade = unidadeRepository.findById(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId));
        if (!unidade.isAtivo()) {
            throw new NegocioException("UNIDADE_INATIVA", "A unidade está inativa.");
        }
        validarNomeUnico(unidadeId, dto.nome(), null);

        Comissao comissao = new Comissao();
        comissao.setUnidade(unidade);
        preencher(comissao, dto);
        comissaoRepository.save(comissao);

        ComissaoResponseDTO resposta = toResponse(comissao, ContagemComissaoDTO.VAZIA);
        auditoria.registrar(ENTIDADE, comissao.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public ComissaoResponseDTO atualizar(Long id, ComissaoRequestDTO dto) {
        Comissao comissao = carregarComAcesso(id);
        validarNomeUnico(comissao.getUnidade().getId(), dto.nome(), id);
        ComissaoResponseDTO antes = toResponse(comissao);
        preencher(comissao, dto);
        comissaoRepository.saveAndFlush(comissao);
        ComissaoResponseDTO depois = toResponse(comissao);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public ComissaoResponseDTO alterarStatus(Long id, boolean ativo) {
        Comissao comissao = carregarComAcesso(id);
        if (ativo && !comissao.getUnidade().isAtivo()) {
            throw new NegocioException("UNIDADE_INATIVA", "A unidade desta comissão está inativa.");
        }
        ComissaoResponseDTO antes = toResponse(comissao);
        comissao.setAtivo(ativo);
        comissaoRepository.saveAndFlush(comissao);
        ComissaoResponseDTO depois = toResponse(comissao);
        auditoria.registrar(ENTIDADE, id, ativo ? AcaoAuditoria.EDICAO : AcaoAuditoria.INATIVACAO, antes, depois);
        return depois;
    }

    /** Define SEM_CONTATO (ou outro status) manualmente, ou volta ao calculo automatico. */
    @Transactional
    public ComissaoResponseDTO alterarStatusDiretoria(Long id, StatusDiretoriaRequestDTO dto) {
        Comissao comissao = carregarComAcesso(id);
        ComissaoResponseDTO antes = toResponse(comissao);
        if (dto.automatico()) {
            comissao.setStatusDiretoriaManual(false);
            comissao.setStatusDiretoria(calcularStatus(id));
        } else {
            if (dto.statusDiretoria() == null) {
                throw new NegocioException("STATUS_OBRIGATORIO", "Informe o status da diretoria.");
            }
            comissao.setStatusDiretoriaManual(true);
            comissao.setStatusDiretoria(dto.statusDiretoria());
        }
        comissaoRepository.saveAndFlush(comissao);
        ComissaoResponseDTO depois = toResponse(comissao);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    /** Recalcula o status apos mudancas nos vinculos (se nao estiver fixado manualmente). */
    @Transactional
    public void recalcularStatus(Comissao comissao) {
        if (!comissao.isStatusDiretoriaManual()) {
            comissao.setStatusDiretoria(calcularStatus(comissao.getId()));
        }
    }

    // ------------------------------------------------------------------

    Comissao carregarComAcesso(Long id) {
        Comissao comissao = comissaoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Comissão", id));
        escopo.verificarAcesso(comissao.getUnidade().getId());
        return comissao;
    }

    private StatusDiretoria calcularStatus(Long comissaoId) {
        long preenchidos = vinculoRepository.contarCargosPreenchidos(comissaoId, Cargo.DIRETORIA);
        return preenchidos == Cargo.DIRETORIA.size() ? StatusDiretoria.OK : StatusDiretoria.FALTA_INTEGRANTES;
    }

    private ComissaoResponseDTO toResponse(Comissao c) {
        return toResponse(c, contar(List.of(c.getId())).getOrDefault(c.getId(), ContagemComissaoDTO.VAZIA));
    }

    private ComissaoResponseDTO toResponse(Comissao c, ContagemComissaoDTO contagem) {
        return new ComissaoResponseDTO(c.getId(), c.getUnidade().getId(), c.getUnidade().getNome(), c.getNome(),
                c.getDescricao(), c.getStatusDiretoria(), c.isStatusDiretoriaManual(), c.isAtivo(), contagem);
    }

    /** Contagens por comissao a partir de uma unica consulta agrupada. */
    public Map<Long, ContagemComissaoDTO> contar(List<Long> ids) {
        Map<Long, long[]> acc = new HashMap<>(); // [advogados, diretoria, membros, estOuv, pendentes]
        Map<Long, java.util.Set<Cargo>> cargosDiretoria = new HashMap<>();
        if (ids.isEmpty()) {
            return Map.of();
        }
        for (Object[] linha : vinculoRepository.contarPorComissao(ids)) {
            Long comissaoId = (Long) linha[0];
            Cargo cargo = (Cargo) linha[1];
            StatusVinculo status = (StatusVinculo) linha[2];
            long qtd = (Long) linha[3];
            long[] a = acc.computeIfAbsent(comissaoId, k -> new long[5]);
            if (status == StatusVinculo.PENDENTE) {
                a[4] += qtd;
            } else if (status == StatusVinculo.APROVADO) {
                if (cargo.isDiretoria()) {
                    a[0] += qtd;
                    cargosDiretoria.computeIfAbsent(comissaoId, k -> java.util.EnumSet.noneOf(Cargo.class)).add(cargo);
                } else if (cargo == Cargo.MEMBRO) {
                    a[0] += qtd;
                    a[2] += qtd;
                } else {
                    a[3] += qtd;
                }
            }
        }
        Map<Long, ContagemComissaoDTO> resultado = new HashMap<>();
        acc.forEach((id, a) -> {
            long preenchidos = cargosDiretoria.getOrDefault(id, java.util.Set.of()).size();
            resultado.put(id, new ContagemComissaoDTO(a[0], preenchidos, Cargo.DIRETORIA.size() - preenchidos, a[2],
                    a[3], a[4], a[0] + a[3]));
        });
        return resultado;
    }

    private void validarNomeUnico(Long unidadeId, String nome, Long id) {
        String normalizado = TextoUtils.normalizar(nome);
        boolean existe = id == null
                ? comissaoRepository.existsByUnidadeIdAndNomeNormalizado(unidadeId, normalizado)
                : comissaoRepository.existsByUnidadeIdAndNomeNormalizadoAndIdNot(unidadeId, normalizado, id);
        if (existe) {
            throw new NegocioException("COMISSAO_DUPLICADA", "Já existe uma comissão com este nome nesta unidade.");
        }
    }

    private void preencher(Comissao comissao, ComissaoRequestDTO dto) {
        comissao.setNome(dto.nome().trim().replaceAll("\\s+", " "));
        comissao.setNomeNormalizado(TextoUtils.normalizar(dto.nome()));
        comissao.setDescricao(dto.descricao() == null || dto.descricao().isBlank() ? null : dto.descricao().trim());
    }
}
