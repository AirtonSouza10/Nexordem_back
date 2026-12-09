package com.nexordem.mailing.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Envio de teste: ate 5 enderecos, com os dados de um contato real (ou de exemplo). */
public record EnvioTesteRequestDTO(@NotNull Long unidadeId, @Size(max = 250) String assunto,
        @Size(max = 250) String preHeader, @NotBlank String html, Long contatoId,
        @NotEmpty @Size(max = 5) List<String> emails) {
}
