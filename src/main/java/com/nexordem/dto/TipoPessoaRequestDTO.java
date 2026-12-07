package com.nexordem.dto;

import com.nexordem.enumerator.Cargo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TipoPessoaRequestDTO(
        @NotBlank(message = "Informe o nome") @Size(max = 60, message = "Máximo de 60 caracteres") String nome,
        @NotNull(message = "Informe o cargo padrão") Cargo cargoPadrao,
        boolean permiteDiretoria,
        boolean publico) {
}
