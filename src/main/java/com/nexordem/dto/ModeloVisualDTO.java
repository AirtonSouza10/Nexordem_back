package com.nexordem.dto;

import jakarta.validation.constraints.NotBlank;
import tools.jackson.databind.JsonNode;

/** Modelo de e-mail de evento no editor visual do mailing: estado do editor e HTML compilado. */
public record ModeloVisualDTO(JsonNode conteudoJson, @NotBlank String html) {
}
