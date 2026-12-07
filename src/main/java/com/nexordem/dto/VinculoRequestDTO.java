package com.nexordem.dto;

import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.StatusContato;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VinculoRequestDTO(
        @NotNull(message = "Informe a pessoa") Long pessoaId,
        @NotNull(message = "Informe o cargo") Cargo cargo,
        StatusContato statusContato,
        @Size(max = 2000, message = "Máximo de 2000 caracteres") String observacoes) {
}
