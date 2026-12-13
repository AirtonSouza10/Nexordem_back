package com.nexordem.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.nexordem.entidade.TipoPessoa;

public interface TipoPessoaRepository extends JpaRepository<TipoPessoa, Long> {

    Optional<TipoPessoa> findByEmpresaIdAndCodigo(Long empresaId, String codigo);

    Optional<TipoPessoa> findByIdAndEmpresaId(Long id, Long empresaId);

    boolean existsByEmpresaIdAndCodigo(Long empresaId, String codigo);

    boolean existsByEmpresaIdAndNomeIgnoreCase(Long empresaId, String nome);

    boolean existsByEmpresaIdAndNomeIgnoreCaseAndIdNot(Long empresaId, String nome, Long id);

    List<TipoPessoa> findByEmpresaIdOrderByOrdemAscNomeAsc(Long empresaId);

    List<TipoPessoa> findByEmpresaIdAndAtivoTrueAndPublicoTrueOrderByOrdemAscNomeAsc(Long empresaId);

    @Query("select count(p) from Pessoa p where p.tipo.id = :id")
    long contarPessoas(Long id);
}
