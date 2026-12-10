package com.nexordem.mailing.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RemetenteRequestDTO(@NotNull Long unidadeId, @NotBlank @Size(max = 120) String nome,
        @NotBlank @Email @Size(max = 150) String email) {
}
