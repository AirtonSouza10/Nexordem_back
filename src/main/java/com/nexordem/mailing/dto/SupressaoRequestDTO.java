package com.nexordem.mailing.dto;

import com.nexordem.mailing.enumerator.MotivoSupressao;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SupressaoRequestDTO(@NotNull Long unidadeId, @NotBlank @Size(max = 150) String email,
        MotivoSupressao motivo, @Size(max = 300) String observacao) {
}
