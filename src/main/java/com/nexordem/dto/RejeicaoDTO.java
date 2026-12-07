package com.nexordem.dto;

import jakarta.validation.constraints.Size;

public record RejeicaoDTO(@Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
}
