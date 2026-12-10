package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

import com.nexordem.mailing.enumerator.MotivoSupressao;

public record SupressaoDTO(Long id, Long unidadeId, String email, MotivoSupressao motivo, String observacao,
        LocalDateTime criadoEm) {
}
