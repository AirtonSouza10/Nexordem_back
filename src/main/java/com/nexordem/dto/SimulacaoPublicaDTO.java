package com.nexordem.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SimulacaoPublicaDTO(@NotNull(message = "Escolha a categoria") Long categoriaId,
        @Size(max = 30) String cupom, @Size(max = 14) String cpf) {
}
