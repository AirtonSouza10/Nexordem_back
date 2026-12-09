package com.nexordem.mailing.dto;

import java.util.List;

import com.nexordem.mailing.enumerator.TipoDestinatario;

import jakarta.validation.constraints.NotNull;

/** Quem recebe: categorias inteiras, contatos escolhidos ou um contato/e-mail so (INDIVIDUAL). */
public record DestinatariosRequestDTO(
        @NotNull Long unidadeId,
        @NotNull TipoDestinatario tipoDestinatario,
        List<Long> categoriaIds,
        List<Long> contatoIds,
        String emailAvulso,
        String nomeAvulso) {
}
