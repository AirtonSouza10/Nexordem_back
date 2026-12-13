package com.nexordem.dto;

import jakarta.validation.constraints.NotNull;

public record ComissaoPosseRequestDTO(@NotNull(message = "Escolha a comissão") Long comissaoId) {
}
