package com.nexordem.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** cargaHoraria em minutos; vazia = duracao entre inicio e fim. */
public record SessaoEventoRequestDTO(
        @NotBlank(message = "Informe o título") @Size(max = 200, message = "Máximo de 200 caracteres") String titulo,
        @Size(max = 5000, message = "Máximo de 5000 caracteres") String descricao,
        @NotNull(message = "Informe o início") LocalDateTime inicio,
        @NotNull(message = "Informe o término") LocalDateTime fim,
        @Size(max = 200, message = "Máximo de 200 caracteres") String local,
        @Min(value = 0, message = "Carga horária inválida") Integer cargaHoraria,
        Integer ordem) {
}
