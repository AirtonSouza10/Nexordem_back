package com.nexordem.dto;

import java.util.Set;

import com.nexordem.enumerator.Perfil;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Senha obrigatoria na criacao; na edicao, se vier preenchida, e trocada. */
public record UsuarioRequestDTO(
        @NotBlank(message = "Informe o nome") @Size(max = 150, message = "Máximo de 150 caracteres") String nome,
        @NotBlank(message = "Informe o e-mail") @Email(message = "E-mail inválido") @Size(max = 150) String email,
        @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres") String senha,
        @NotNull(message = "Informe o perfil") Perfil perfil,
        Set<Long> unidadeIds) {
}
