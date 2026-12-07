package com.nexordem.dto;

import com.nexordem.enumerator.TipoPessoa;

/** Usado nas listagens: CPF sempre mascarado. */
public record PessoaResumoDTO(Long id, String nomeCompleto, String cpfMascarado, String oabNumero, String oabUf,
        TipoPessoa tipo, boolean licenciadoOab, String email, String telefone, boolean ativo) {
}
