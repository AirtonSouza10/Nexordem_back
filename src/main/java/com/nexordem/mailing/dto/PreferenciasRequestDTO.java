package com.nexordem.mailing.dto;

import jakarta.validation.constraints.NotNull;

/** Troca a area de interesse (categoria) do contato pela pagina de preferencias. */
public record PreferenciasRequestDTO(@NotNull Long categoriaId) {
}
