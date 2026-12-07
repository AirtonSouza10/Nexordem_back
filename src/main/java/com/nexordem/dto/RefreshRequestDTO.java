package com.nexordem.dto;

import jakarta.validation.constraints.NotBlank;

public record RefreshRequestDTO(@NotBlank(message = "Informe o refresh token") String refreshToken) {
}
