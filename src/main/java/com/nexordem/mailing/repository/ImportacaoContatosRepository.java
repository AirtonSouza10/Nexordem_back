package com.nexordem.mailing.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.mailing.entidade.ImportacaoContatos;

public interface ImportacaoContatosRepository extends JpaRepository<ImportacaoContatos, Long> {
}
