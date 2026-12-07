package com.nexordem.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Dados pessoais informados na inscricao de evento (formulario publico, manual ou planilha). */
public record DadosParticipanteDTO(
        @NotBlank(message = "Informe o nome completo") @Size(max = 200, message = "Máximo de 200 caracteres") String nomeCompleto,
        @NotBlank(message = "Informe o CPF") @Size(max = 14, message = "CPF inválido") String cpf,
        @NotBlank(message = "Informe o e-mail") @Email(message = "E-mail inválido") @Size(max = 150) String email,
        @Size(max = 20, message = "Telefone inválido") String telefone,
        @Pattern(regexp = "^[0-9A-Za-z.-]{0,20}$", message = "Número da OAB inválido") String oabNumero,
        @Pattern(regexp = "^([A-Za-z]{2})?$", message = "UF da OAB inválida") String oabUf) {
}
