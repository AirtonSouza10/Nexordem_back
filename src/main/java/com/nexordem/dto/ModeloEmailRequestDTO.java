package com.nexordem.dto;

import com.nexordem.enumerator.FinalidadeEmail;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ModeloEmailRequestDTO(
        Long unidadeId,
        @NotBlank(message = "Informe o nome") @Size(max = 120, message = "Máximo de 120 caracteres") String nome,
        @NotNull(message = "Informe a finalidade") FinalidadeEmail finalidade,
        @NotBlank(message = "Informe o assunto") @Size(max = 200, message = "Máximo de 200 caracteres") String assunto,
        @NotBlank(message = "Escreva o texto do e-mail") @Size(max = 1048576, message = "Texto muito longo") String corpoHtml,
        Boolean ativo) {
}
