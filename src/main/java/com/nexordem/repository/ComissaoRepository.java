package com.nexordem.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.nexordem.entidade.Comissao;

public interface ComissaoRepository extends JpaRepository<Comissao, Long>, JpaSpecificationExecutor<Comissao> {
}
