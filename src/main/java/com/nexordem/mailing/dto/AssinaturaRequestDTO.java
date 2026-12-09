package com.nexordem.mailing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param nome      nome da assinatura na lista (ex.: "Assinatura da diretoria")
 * @param daUnidade true = assinatura da unidade (so gestores); false = pessoal
 * @param padrao    vem selecionada no bloco "Assinatura" do editor
 */
public record AssinaturaRequestDTO(
        @NotNull Long unidadeId,
        @NotBlank @Size(max = 80) String nome,
        boolean daUnidade,
        boolean padrao,
        @NotNull @Valid AssinaturaConteudoDTO conteudo) {
}
