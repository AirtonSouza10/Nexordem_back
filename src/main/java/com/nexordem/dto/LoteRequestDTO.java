package com.nexordem.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LoteRequestDTO(
        @NotEmpty(message = "Selecione ao menos uma inscrição") @Size(max = 200, message = "Máximo de 200 inscrições por vez") List<@NotNull Long> ids,
        @Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
}
