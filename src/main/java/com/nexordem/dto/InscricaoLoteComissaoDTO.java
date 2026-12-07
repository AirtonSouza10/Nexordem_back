package com.nexordem.dto;

import jakarta.validation.constraints.NotNull;

public record InscricaoLoteComissaoDTO(@NotNull(message = "Escolha a comissão") Long comissaoId,
        @NotNull(message = "Escolha a categoria") Long categoriaId, Boolean comprovanteAprovado) {
}
