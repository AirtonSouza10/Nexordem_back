package com.nexordem.dto;

import java.util.List;

/** Resultado de inscricoes em lote ou importacao: cada linha que nao entrou traz o motivo. */
public record ResultadoImportacaoDTO(int criadas, int jaInscritas, List<Falha> falhas) {

    public record Falha(String linha, String motivo) {
    }
}
