package com.nexordem.dto;

import java.util.List;

/** Resultado de uma operacao em lote: cada item e processado de forma independente. */
public record ResultadoLoteDTO(List<Long> processados, List<Falha> falhas) {

    public record Falha(Long id, String codigo, String mensagem) {
    }
}
