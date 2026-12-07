package com.nexordem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RevogarCertificadoDTO(@NotBlank(message = "Informe o motivo") @Size(max = 500) String motivo) {
}
