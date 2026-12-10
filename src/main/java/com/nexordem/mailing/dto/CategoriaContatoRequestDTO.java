package com.nexordem.mailing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CategoriaContatoRequestDTO(
        @NotNull Long unidadeId,
        @NotBlank @Size(max = 80) String nome,
        @Size(max = 300) String descricao,
        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Cor inválida (use #RRGGBB)") String cor,
        Boolean ativo) {
}
