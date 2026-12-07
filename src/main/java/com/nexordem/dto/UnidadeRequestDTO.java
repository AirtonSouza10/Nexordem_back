package com.nexordem.dto;

import com.nexordem.enumerator.TipoUnidade;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UnidadeRequestDTO(
        @NotBlank(message = "Informe o nome") @Size(max = 150, message = "Máximo de 150 caracteres") String nome,
        @NotNull(message = "Informe o tipo") TipoUnidade tipo,
        @Size(max = 100, message = "Máximo de 100 caracteres") String cidade,
        @Pattern(regexp = "^[A-Za-z]{2}$", message = "UF inválida") String uf,
        Long unidadePaiId) {
}
