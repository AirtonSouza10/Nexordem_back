package com.nexordem.mailing.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Inscricao pelo formulario publico. {@code consentimento} precisa vir marcado. */
public record InscricaoListaRequestDTO(@NotBlank @Size(max = 200) String nome,
        @NotBlank @Email @Size(max = 150) String email, Long categoriaId, Boolean consentimento,
        @Size(max = 4000) String captcha) {
}
