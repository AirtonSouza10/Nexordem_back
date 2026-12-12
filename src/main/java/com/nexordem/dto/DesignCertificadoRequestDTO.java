package com.nexordem.dto;

import java.util.Map;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * Design do editor de certificados para a previa ou o PDF de teste.
 *
 * @param valores troca alguns dados de exemplo (ex.: participante.nome)
 * @param unidadeId unidade do template (logotipos, fontes enviadas); nula = do sistema
 * @param eventoId com `inscricao`: usa os dados reais desta inscricao do evento
 * @param inscricao codigo da inscricao (ex.: EVT-Z4FS36)
 * @param nomeLongo troca o nome por um nome bem longo, para ver se cabe
 */
public record DesignCertificadoRequestDTO(@NotNull JsonNode design, Map<String, String> valores, Long unidadeId,
        Long eventoId, @Size(max = 30) String inscricao, Boolean nomeLongo) {
}
