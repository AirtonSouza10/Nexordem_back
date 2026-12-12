package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.mailing.enumerator.CategoriaTemplate;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.enumerator.ModoEdicao;

import tools.jackson.databind.JsonNode;

/**
 * Template completo. O editor abre pelo conteudoJson (estado do editor) ou, nos de fabrica, pelo mjml.
 */
public record TemplateDTO(Long id, Long unidadeId, String nome, String descricao, CategoriaTemplate categoria,
        String assunto, String preHeader, ModoEdicao modoEdicao, boolean sistema, boolean ativo, int versao,
        String thumbnailUrl, boolean podeEditar, JsonNode conteudoJson, String mjml, String htmlCompilado,
        LocalDateTime criadoEm, LocalDateTime atualizadoEm, EscopoTemplate escopo,
        FinalidadeEmailEvento finalidade, Long eventoId, boolean padrao) {
}
