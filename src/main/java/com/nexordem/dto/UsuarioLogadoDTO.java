package com.nexordem.dto;

import java.util.List;

import com.nexordem.enumerator.Perfil;

public record UsuarioLogadoDTO(Long id, String nome, String email, Perfil perfil, List<UnidadeResumoDTO> unidades,
        PreferenciasUsuarioDTO preferencias) {
}
