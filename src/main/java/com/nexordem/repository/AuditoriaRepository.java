package com.nexordem.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.Auditoria;

public interface AuditoriaRepository extends JpaRepository<Auditoria, Long> {

    List<Auditoria> findByEntidadeAndEntidadeIdOrderByIdAsc(String entidade, Long entidadeId);
}
