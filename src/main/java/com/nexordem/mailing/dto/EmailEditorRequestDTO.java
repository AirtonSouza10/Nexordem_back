package com.nexordem.mailing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * E-mail montado no editor, para pre-visualizar ou conferir. html: HTML compilado (MJML) com as variaveis.
 * contatoId: dados de um contato real (nulo = dados de exemplo).
 */
public record EmailEditorRequestDTO(@NotNull Long unidadeId, @Size(max = 250) String assunto,
        @Size(max = 250) String preHeader, @NotBlank String html, Long contatoId) {
}
