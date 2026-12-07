package com.nexordem.repository;

import java.util.Collection;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.TipoUnidade;

public interface UnidadeRepository extends JpaRepository<Unidade, Long>, JpaSpecificationExecutor<Unidade> {

    /** Subsecoes cuja unidade pai esta entre as informadas. */
    @Query("select u.id from Unidade u where u.unidadePai.id in :paisIds")
    Set<Long> findIdsFilhas(@Param("paisIds") Collection<Long> paisIds);

    boolean existsByNomeIgnoreCaseAndTipo(String nome, TipoUnidade tipo);

    boolean existsByNomeIgnoreCaseAndTipoAndIdNot(String nome, TipoUnidade tipo, Long id);

    java.util.List<com.nexordem.entidade.Unidade> findByAtivoTrueOrderByTipoAscNomeAsc();
}
