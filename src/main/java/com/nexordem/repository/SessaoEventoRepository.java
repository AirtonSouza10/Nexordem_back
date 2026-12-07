package com.nexordem.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.SessaoEvento;

public interface SessaoEventoRepository extends JpaRepository<SessaoEvento, Long> {

    List<SessaoEvento> findByEventoIdOrderByOrdemAscInicioAscIdAsc(Long eventoId);

    @Query("select coalesce(sum(s.cargaHoraria), 0) from SessaoEvento s where s.evento.id = :eventoId")
    long somarCargaHoraria(@Param("eventoId") Long eventoId);

    long countByEventoId(Long eventoId);
}
