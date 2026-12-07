package com.nexordem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelamentoEventoDTO(
        @NotBlank(message = "Informe o motivo") @Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
}
