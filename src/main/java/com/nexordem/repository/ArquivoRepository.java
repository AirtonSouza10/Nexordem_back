package com.nexordem.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.Arquivo;

public interface ArquivoRepository extends JpaRepository<Arquivo, UUID> {
}
