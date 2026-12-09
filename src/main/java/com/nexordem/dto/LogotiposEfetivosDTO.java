package com.nexordem.dto;

import java.util.List;

/** Conjunto de logotipos efetivos de uma unidade (ou do cliente, sem unidade). */
public record LogotiposEfetivosDTO(Long unidadeId, String unidadeNome, LogotipoEfetivoDTO principal,
        LogotipoEfetivoDTO fundoEscuro, LogotipoEfetivoDTO simbolo, LogotipoEfetivoDTO monocromatico,
        List<LogotipoEfetivoDTO> parceiros) {
}
