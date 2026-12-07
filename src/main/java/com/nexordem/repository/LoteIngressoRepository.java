package com.nexordem.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.LoteIngresso;

public interface LoteIngressoRepository extends JpaRepository<LoteIngresso, Long> {

    List<LoteIngresso> findByEventoIdOrderByOrdemAscInicioVigenciaAscIdAsc(Long eventoId);
}
