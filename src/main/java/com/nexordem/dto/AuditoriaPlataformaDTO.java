package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.PapelPlataforma;

import tools.jackson.databind.JsonNode;

/**
 * Registro da auditoria visto pelo administrador master: inclui o papel de quem fez a acao e a empresa afetada (nula
 * nas acoes sobre o catalogo de sistemas).
 */
public record AuditoriaPlataformaDTO(Long id, LocalDateTime dataHora, Long usuarioId, String usuarioNome,
        PapelPlataforma usuarioPapel, Long empresaId, String empresaNome, String entidade, Long entidadeId,
        AcaoAuditoria acao, JsonNode dadosAntes, JsonNode dadosDepois) {
}
