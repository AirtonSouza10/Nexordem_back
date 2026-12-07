package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.StatusContato;
import com.nexordem.enumerator.StatusVinculo;

/** Comissoes e cargos de uma pessoa (ficha). */
public record PessoaVinculoDTO(Long vinculoId, Long comissaoId, String comissaoNome, Long unidadeId,
        String unidadeNome, Cargo cargo, StatusVinculo status, StatusContato statusContato,
        LocalDateTime dataInscricao) {
}
