package com.nexordem.mailing.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LoteContatosDTO(@NotNull Long unidadeId, @NotEmpty @Size(max = 5000) List<Long> ids,
        @NotNull Acao acao, Long categoriaId) {

    public enum Acao {
        MOVER, EXCLUIR
    }
}
