package com.nexordem.service;

import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.UnidadeResponseDTO;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mapper.UnidadeMapper;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.security.EscopoUnidadeService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UnidadeService {

    private final UnidadeRepository unidadeRepository;
    private final UnidadeMapper unidadeMapper;
    private final EscopoUnidadeService escopo;

    @Transactional(readOnly = true)
    public Page<UnidadeResponseDTO> listar(String nome, TipoUnidade tipo, Boolean ativo, Pageable pageable) {
        Specification<Unidade> spec = (root, query, cb) -> cb.conjunction();
        if (nome != null && !nome.isBlank()) {
            String termo = "%" + nome.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.like(cb.lower(root.get("nome")), termo));
        }
        if (tipo != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("tipo"), tipo));
        }
        if (ativo != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("ativo"), ativo));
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
        Unidade unidade = unidadeRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", id));
        escopo.verificarAcesso(unidade.getId());
        return unidadeMapper.toResponse(unidade);
    }
}
