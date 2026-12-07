package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.OrigemVinculo;
import com.nexordem.enumerator.StatusContato;
import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.enumerator.TipoPessoa;

public record VinculoResponseDTO(Long id, Long comissaoId, String comissaoNome, Long unidadeId, String unidadeNome,
        Long pessoaId, String pessoaNome,
        TipoPessoa pessoaTipo, String cpfMascarado, String oabNumero, String oabUf, String email, String telefone,
        boolean licenciadoOab, Cargo cargo, StatusVinculo status, StatusContato statusContato,
        LocalDateTime dataInscricao, LocalDateTime dataAprovacao, String aprovadoPorNome, OrigemVinculo origem,
        String observacoes) {
}
