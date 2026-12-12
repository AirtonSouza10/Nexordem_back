package com.nexordem.mailing.dto;

import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.mailing.enumerator.CategoriaTemplate;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.enumerator.ModoEdicao;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * @param unidadeId    nulo = template global (so SUPER_ADMIN)
 * @param conteudoJson estado do editor (ou mjml, um dos dois)
 * @param html         HTML compilado pelo editor
 * @param escopo       nulo = MAILING
 * @param finalidade   obrigatoria nos transacionais de evento
 * @param padrao       padrao da finalidade no nivel (unidade ou sistema)
 */
public record TemplateRequestDTO(
        Long unidadeId,
        @NotBlank @Size(max = 120) String nome,
        @Size(max = 300) String descricao,
        @NotNull CategoriaTemplate categoria,
        @Size(max = 250) String assunto,
        @Size(max = 250) String preHeader,
        @NotNull ModoEdicao modoEdicao,
        JsonNode conteudoJson,
        String mjml,
        @NotBlank String html,
        EscopoTemplate escopo,
        FinalidadeEmailEvento finalidade,
        Boolean padrao) {
}
