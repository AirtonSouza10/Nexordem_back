package com.nexordem.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.Auditoria;

public interface AuditoriaRepository extends JpaRepository<Auditoria, Long>, JpaSpecificationExecutor<Auditoria> {

    @Query("select distinct a.entidade from Auditoria a where a.empresaId = :empresaId order by a.entidade")
    List<String> findEntidades(@Param("empresaId") Long empresaId);

    @Query("select distinct a.entidade from Auditoria a order by a.entidade")
    List<String> findTodasEntidades();

    List<Auditoria> findByEntidadeAndEntidadeIdOrderByIdAsc(String entidade, Long entidadeId);
}
