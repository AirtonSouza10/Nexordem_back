package com.nexordem.dto;

import java.util.List;
import java.util.Set;

import com.nexordem.enumerator.Perfil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cadastro de usuario pelo administrador da empresa. Senha obrigatoria na criacao; na edicao, se vier preenchida, e
 * trocada.
 * <ul>
 * <li>{@code administrador = true}: administrador da empresa (todos os sistemas liberados, gerencia usuarios).</li>
 * <li>senao, {@code acessos}: um perfil por sistema liberado para a empresa (sistemas fora da lista ficam sem
 * acesso).</li>
 * <li>Sem {@code administrador} nem {@code acessos}: formato antigo, {@code perfil} no sistema atual.</li>
 * </ul>
 */
public record UsuarioRequestDTO(
        @NotBlank(message = "Informe o nome") @Size(max = 150, message = "Máximo de 150 caracteres") String nome,
        @NotBlank(message = "Informe o e-mail") @Email(message = "E-mail inválido") @Size(max = 150) String email,
        @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres") String senha,
        Perfil perfil,
        Set<Long> unidadeIds,
        Boolean administrador,
        @Valid List<Acesso> acessos) {

    /** Acesso a um sistema (codigo do catalogo) com o perfil do usuario nele. */
    public record Acesso(@NotBlank(message = "Informe o sistema") String sistema,
            @NotNull(message = "Informe o perfil no sistema") Perfil perfil) {
    }
}
