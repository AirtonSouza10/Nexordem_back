package com.nexordem.dto;

import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Formulario publico de inscricao. O campo {@code site} e uma armadilha para robos (honeypot):
 * fica escondido no formulario e deve chegar vazio.
 */
public record InscricaoPublicaDTO(
        @NotBlank(message = "Informe o nome completo") @Size(max = 200, message = "Máximo de 200 caracteres") String nomeCompleto,
        @NotBlank(message = "Informe o CPF") @Size(max = 14, message = "CPF inválido") String cpf,
        @NotBlank(message = "Informe se você é advogado(a), estudante ou ouvinte") @Size(max = 30) String tipo,
        @Pattern(regexp = "^[0-9A-Za-z.-]{0,20}$", message = "Número da OAB inválido") String oabNumero,
        @Pattern(regexp = "^([A-Za-z]{2})?$", message = "UF da OAB inválida") String oabUf,
        Boolean licenciadoOab,
        @Size(max = 200, message = "Máximo de 200 caracteres") String instituicaoEnsino,
        @NotBlank(message = "Informe o e-mail") @Email(message = "E-mail inválido") @Size(max = 150) String email,
        @NotBlank(message = "Informe o telefone") @Size(max = 20, message = "Telefone inválido") String telefone,
        @NotNull(message = "Selecione a unidade") Long unidadeId,
        @NotEmpty(message = "Selecione ao menos uma comissão") @Size(max = 10, message = "Selecione no máximo 10 comissões") List<@NotNull Long> comissaoIds,
        Boolean consentimento,
        String site) {
}
