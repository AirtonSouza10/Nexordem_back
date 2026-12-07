package com.nexordem.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.CategoriaParticipante;

public interface CategoriaParticipanteRepository extends JpaRepository<CategoriaParticipante, Long> {

    List<CategoriaParticipante> findAllByOrderByOrdemAscNomeAsc();

    List<CategoriaParticipante> findByAtivoTrueOrderByOrdemAscNomeAsc();

    boolean existsByCodigo(String codigo);

    boolean existsByNomeIgnoreCaseAndIdNot(String nome, Long id);

    boolean existsByNomeIgnoreCase(String nome);
}
