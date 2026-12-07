package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.AcaoAuditoria;

import tools.jackson.databind.JsonNode;

/** Registro da auditoria; dadosAntes/dadosDepois sao os DTOs gravados na hora da acao. */
public record AuditoriaDTO(Long id, LocalDateTime dataHora, Long usuarioId, String usuarioNome, String entidade,
        Long entidadeId, AcaoAuditoria acao, JsonNode dadosAntes, JsonNode dadosDepois) {
}
