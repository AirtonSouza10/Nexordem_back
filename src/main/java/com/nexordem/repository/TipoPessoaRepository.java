package com.nexordem.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.nexordem.entidade.TipoPessoa;

public interface TipoPessoaRepository extends JpaRepository<TipoPessoa, Long> {

    Optional<TipoPessoa> findByCodigo(String codigo);

    boolean existsByCodigo(String codigo);

    boolean existsByNomeIgnoreCase(String nome);

    boolean existsByNomeIgnoreCaseAndIdNot(String nome, Long id);

    List<TipoPessoa> findAllByOrderByOrdemAscNomeAsc();

    List<TipoPessoa> findByAtivoTrueAndPublicoTrueOrderByOrdemAscNomeAsc();

    @Query("select count(p) from Pessoa p where p.tipo.id = :id")
    long contarPessoas(Long id);
}
