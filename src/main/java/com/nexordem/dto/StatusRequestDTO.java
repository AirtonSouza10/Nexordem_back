package com.nexordem.dto;

import jakarta.validation.constraints.NotNull;

public record StatusRequestDTO(@NotNull(message = "Informe se está ativo") Boolean ativo) {
}
