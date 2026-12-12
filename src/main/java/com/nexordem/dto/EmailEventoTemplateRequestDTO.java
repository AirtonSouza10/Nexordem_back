package com.nexordem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/** Conteudo do editor para o template personalizado do evento. */
public record EmailEventoTemplateRequestDTO(@Size(max = 250) String assunto, @Size(max = 250) String preHeader,
        JsonNode conteudoJson, String mjml, @NotBlank String html) {
}
