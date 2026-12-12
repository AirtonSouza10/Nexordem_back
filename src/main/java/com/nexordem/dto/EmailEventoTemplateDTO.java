package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.FinalidadeEmailEvento;

import tools.jackson.databind.JsonNode;

/** Template personalizado de um e-mail do evento, para o editor (abre pelo conteudoJson ou pelo mjml). */
public record EmailEventoTemplateDTO(Long id, Long eventoId, Long unidadeId, FinalidadeEmailEvento finalidade,
        String rotulo, String nome, String assunto, String preHeader, JsonNode conteudoJson, String mjml,
        String htmlCompilado, int versao, LocalDateTime atualizadoEm) {
}
