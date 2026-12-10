package com.nexordem.mailing.dto;

import com.nexordem.mailing.enumerator.StatusContato;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Reativar um descadastrado exige {@code novoConsentimento} = true (registrado com data). */
public record StatusContatoRequestDTO(@NotNull StatusContato status, @Size(max = 300) String motivo,
        Boolean novoConsentimento) {

    public boolean consentiu() {
        return Boolean.TRUE.equals(novoConsentimento);
    }
}
