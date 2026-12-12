package com.nexordem.dto;

import tools.jackson.databind.JsonNode;

/** Conteudo de um template da galeria, para abrir no editor visual da campanha (conteudoJson ou mjml). */
public record ConteudoModeloCampanhaDTO(Long id, String nome, String assunto, String preHeader, JsonNode conteudoJson,
        String mjml, String html) {
}
