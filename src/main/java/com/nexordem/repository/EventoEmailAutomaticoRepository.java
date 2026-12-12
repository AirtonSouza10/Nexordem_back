package com.nexordem.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.EventoEmailAutomatico;

public interface EventoEmailAutomaticoRepository
        extends JpaRepository<EventoEmailAutomatico, EventoEmailAutomatico.Chave> {

    List<EventoEmailAutomatico> findByEventoId(Long eventoId);
}
