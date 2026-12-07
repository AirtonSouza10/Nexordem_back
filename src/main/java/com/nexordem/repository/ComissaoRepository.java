package com.nexordem.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.nexordem.entidade.Comissao;

public interface ComissaoRepository extends JpaRepository<Comissao, Long>, JpaSpecificationExecutor<Comissao> {

    boolean existsByUnidadeIdAndNomeNormalizado(Long unidadeId, String nomeNormalizado);

    boolean existsByUnidadeIdAndNomeNormalizadoAndIdNot(Long unidadeId, String nomeNormalizado, Long id);

    java.util.List<com.nexordem.entidade.Comissao> findByUnidadeIdAndAtivoTrueOrderByNomeAsc(Long unidadeId);
}
