package com.nexordem.mailing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * Conteudo salvo pelo editor: estado (JSON) e o HTML compilado. Assunto e pre-header, se vierem, tambem sao
 * gravados (o editor mostra os dois).
 */
public record ConteudoCampanhaDTO(JsonNode conteudoJson, @NotBlank String html, @Size(max = 250) String assunto,
        @Size(max = 250) String preHeader) {
}
