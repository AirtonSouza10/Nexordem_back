package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.TipoUnidade;

public record UnidadeResponseDTO(Long id, String nome, TipoUnidade tipo, String cidade, String uf,
        Long unidadePaiId, String unidadePaiNome, boolean ativo, LocalDateTime criadoEm, LocalDateTime atualizadoEm) {
}
