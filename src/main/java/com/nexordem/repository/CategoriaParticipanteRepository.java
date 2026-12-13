package com.nexordem.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.CategoriaParticipante;

public interface CategoriaParticipanteRepository extends JpaRepository<CategoriaParticipante, Long> {

    List<CategoriaParticipante> findByEmpresaIdOrderByOrdemAscNomeAsc(Long empresaId);

    List<CategoriaParticipante> findByEmpresaIdAndAtivoTrueOrderByOrdemAscNomeAsc(Long empresaId);

    Optional<CategoriaParticipante> findByIdAndEmpresaId(Long id, Long empresaId);

    Optional<CategoriaParticipante> findByEmpresaIdAndCodigo(Long empresaId, String codigo);

    boolean existsByEmpresaIdAndCodigo(Long empresaId, String codigo);

    boolean existsByEmpresaIdAndNomeIgnoreCaseAndIdNot(Long empresaId, String nome, Long id);

    boolean existsByEmpresaIdAndNomeIgnoreCase(Long empresaId, String nome);
}
