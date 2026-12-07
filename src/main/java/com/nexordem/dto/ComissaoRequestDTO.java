package com.nexordem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ComissaoRequestDTO(
        @NotBlank(message = "Informe o nome") @Size(max = 200, message = "Máximo de 200 caracteres") String nome,
        @Size(max = 2000, message = "Máximo de 2000 caracteres") String descricao) {
}
