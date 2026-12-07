package com.nexordem.dto;

import jakarta.validation.constraints.Size;

public record MotivoDTO(@Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
}
