package com.nexordem.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.PerguntaFormulario;

public interface PerguntaFormularioRepository extends JpaRepository<PerguntaFormulario, Long> {

    List<PerguntaFormulario> findByEventoIdOrderByOrdemAscIdAsc(Long eventoId);
}
