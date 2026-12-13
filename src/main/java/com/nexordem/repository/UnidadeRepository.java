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

    @Query("select u.empresa.id from Unidade u where u.id = :unidadeId")
    Long findEmpresaId(@Param("unidadeId") Long unidadeId);

    /** Ids de todas as unidades de uma empresa. */
    @Query("select u.id from Unidade u where u.empresa.id = :empresaId")
    Set<Long> findIdsDaEmpresa(@Param("empresaId") Long empresaId);

    boolean existsByEmpresaIdAndNomeIgnoreCaseAndTipo(Long empresaId, String nome, TipoUnidade tipo);

    boolean existsByEmpresaIdAndNomeIgnoreCaseAndTipoAndIdNot(Long empresaId, String nome, TipoUnidade tipo, Long id);

    java.util.List<com.nexordem.entidade.Unidade> findByEmpresaIdAndAtivoTrueOrderByTipoAscNomeAsc(Long empresaId);

    long countByEmpresaId(Long empresaId);
}
