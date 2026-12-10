package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

public record RemetenteDTO(Long id, Long unidadeId, String nome, String email, boolean verificado,
        LocalDateTime verificadoEm, LocalDateTime verificacaoEnviadaEm) {
}
