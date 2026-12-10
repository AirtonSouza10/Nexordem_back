package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

import tools.jackson.databind.JsonNode;

/** Versao anterior. Na lista vem sem o conteudo (conteudoJson, mjml e html nulos). */
public record TemplateVersaoDTO(int versao, LocalDateTime criadoEm, String criadoPorNome, JsonNode conteudoJson,
        String mjml, String htmlCompilado) {
}
