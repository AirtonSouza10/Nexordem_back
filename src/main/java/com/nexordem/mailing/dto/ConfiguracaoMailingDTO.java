package com.nexordem.mailing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Limites de envio das campanhas da unidade. {@code permitirTrocaCategoria}: na pagina de preferencias o contato
 * pode trocar a propria categoria. {@code padrao}: a unidade ainda usa os valores do sistema.
 */
public record ConfiguracaoMailingDTO(Long unidadeId, @NotNull @Min(1) @Max(1000) Integer limitePorMinuto,
        @NotNull @Min(1) @Max(50000) Integer limitePorHora, Boolean permitirTrocaCategoria,
        Boolean padrao) {

    public boolean trocaCategoriaPermitida() {
        return Boolean.TRUE.equals(permitirTrocaCategoria);
    }
}
