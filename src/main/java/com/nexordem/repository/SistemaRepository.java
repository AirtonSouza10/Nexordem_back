package com.nexordem.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.Sistema;

public interface SistemaRepository extends JpaRepository<Sistema, Long> {

    Optional<Sistema> findByCodigo(String codigo);

    List<Sistema> findAllByOrderByOrdemAscNomeAsc();
}
