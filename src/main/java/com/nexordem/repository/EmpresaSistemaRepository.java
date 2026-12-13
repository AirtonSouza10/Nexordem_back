package com.nexordem.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.EmpresaSistema;

public interface EmpresaSistemaRepository extends JpaRepository<EmpresaSistema, Long> {

    @Query("select es from EmpresaSistema es join fetch es.sistema where es.empresa.id = :empresaId order by es.sistema.ordem")
    List<EmpresaSistema> findByEmpresaComSistema(@Param("empresaId") Long empresaId);

    Optional<EmpresaSistema> findByEmpresaIdAndSistemaCodigo(Long empresaId, String codigo);

    long countBySistemaId(Long sistemaId);
}
