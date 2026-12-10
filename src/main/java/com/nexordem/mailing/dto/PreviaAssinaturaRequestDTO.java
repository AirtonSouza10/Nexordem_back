package com.nexordem.mailing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record PreviaAssinaturaRequestDTO(@NotNull Long unidadeId, @NotNull @Valid AssinaturaConteudoDTO conteudo) {
}
