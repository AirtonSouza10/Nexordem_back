package com.nexordem.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.nexordem.entidade.VinculoComissao;

public interface VinculoComissaoRepository
        extends JpaRepository<VinculoComissao, Long>, JpaSpecificationExecutor<VinculoComissao> {
}
