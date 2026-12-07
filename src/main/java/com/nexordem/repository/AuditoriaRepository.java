package com.nexordem.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.Auditoria;

public interface AuditoriaRepository extends JpaRepository<Auditoria, Long> {
}
