package com.nexordem.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * Da acesso ao sistema a um organizador/check-in: liga um usuario existente (usuarioId) ou
 * cria um usuario EQUIPE_EVENTO com o e-mail e a senha informados. Tudo vazio = remove o acesso.
 */
public record AcessoEquipeRequestDTO(
        Long usuarioId,
        @Email(message = "E-mail inválido") @Size(max = 150) String email,
        @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres") String senha) {
}
