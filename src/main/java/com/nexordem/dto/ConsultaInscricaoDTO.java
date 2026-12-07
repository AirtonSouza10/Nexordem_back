package com.nexordem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Participante identifica a inscricao pelo codigo + CPF (sem login). */
public record ConsultaInscricaoDTO(
        @NotBlank(message = "Informe o código da inscrição") @Size(max = 12) String codigo,
        @NotBlank(message = "Informe o CPF") @Size(max = 14) String cpf) {
}
