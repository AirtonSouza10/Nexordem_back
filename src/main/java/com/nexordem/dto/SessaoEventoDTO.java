package com.nexordem.dto;

import java.time.LocalDateTime;

public record SessaoEventoDTO(Long id, Long eventoId, String titulo, String descricao, LocalDateTime inicio,
        LocalDateTime fim, String local, int cargaHoraria, int ordem) {
}
