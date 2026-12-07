package com.nexordem.dto;

import com.nexordem.enumerator.Perfil;

/** Usuario para escolha em listas (ex.: dar acesso a um organizador de evento). */
public record UsuarioOpcaoDTO(Long id, String nome, String email, Perfil perfil) {
}
