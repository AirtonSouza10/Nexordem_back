package com.nexordem.dto;

import java.time.Instant;

public record LoginResponseDTO(String accessToken, String refreshToken, String tipo, Instant expiraEm,
        UsuarioLogadoDTO usuario) {
}
