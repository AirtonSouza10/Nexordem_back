package com.nexordem.dto;

import com.nexordem.enumerator.TipoPessoa;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PessoaRequestDTO(
        @NotBlank(message = "Informe o nome completo") @Size(max = 200, message = "Máximo de 200 caracteres") String nomeCompleto,
        @Size(max = 14, message = "CPF inválido") String cpf,
        @Pattern(regexp = "^[0-9A-Za-z]{0,20}$", message = "Número da OAB inválido") String oabNumero,
        @Pattern(regexp = "^([A-Za-z]{2})?$", message = "UF da OAB inválida") String oabUf,
        @Email(message = "E-mail inválido") @Size(max = 150) String email,
        @Size(max = 20, message = "Telefone inválido") String telefone,
        @NotNull(message = "Informe o tipo") TipoPessoa tipo,
        Boolean licenciadoOab,
        @Size(max = 200, message = "Máximo de 200 caracteres") String instituicaoEnsino) {
}
