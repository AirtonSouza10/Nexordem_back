package com.nexordem.mailing.dto;

import java.util.List;
import java.util.Map;

/** Arquivo lido: colunas, primeiras linhas e o mapeamento sugerido (campo -> indice da coluna). */
public record ImportacaoContatosDTO(Long id, String nomeArquivo, List<String> colunas, List<List<String>> amostra,
        int totalLinhas, Map<String, Integer> sugestao) {
}
