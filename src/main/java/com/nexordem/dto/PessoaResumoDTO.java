package com.nexordem.dto;


/** Usado nas listagens: CPF sempre mascarado. */
public record PessoaResumoDTO(Long id, String nomeCompleto, String cpfMascarado, String oabNumero, String oabUf,
        String tipo, String tipoNome, boolean licenciadoOab, String email, String telefone, boolean ativo) {
}
