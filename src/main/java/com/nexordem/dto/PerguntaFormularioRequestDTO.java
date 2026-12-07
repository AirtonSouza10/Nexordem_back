package com.nexordem.dto;

import java.util.List;

import com.nexordem.enumerator.TipoPergunta;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PerguntaFormularioRequestDTO(
        @NotBlank(message = "Informe a pergunta") @Size(max = 200, message = "Máximo de 200 caracteres") String rotulo,
        @NotNull(message = "Informe o tipo") TipoPergunta tipo,
        @Size(max = 30, message = "Máximo de 30 opções") List<@Size(max = 100, message = "Opção muito longa") String> opcoes,
        Boolean obrigatoria,
        Integer ordem) {
}
