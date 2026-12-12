package com.nexordem.dto;

import java.util.Map;

import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

/**
 * Design do editor de certificados para a previa ou o PDF de exemplo.
 *
 * @param valores troca alguns dados de exemplo (ex.: participante.nome bem longo para testar o ajuste)
 */
public record DesignCertificadoRequestDTO(@NotNull JsonNode design, Map<String, String> valores) {
}
