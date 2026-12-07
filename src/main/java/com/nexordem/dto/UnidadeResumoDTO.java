package com.nexordem.dto;

import com.nexordem.enumerator.TipoUnidade;

public record UnidadeResumoDTO(Long id, String nome, TipoUnidade tipo) {
}
