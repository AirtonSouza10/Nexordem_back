package com.nexordem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.Perfil;

public record UsuarioResponseDTO(Long id, String nome, String email, Perfil perfil, boolean ativo,
        List<UnidadeResumoDTO> unidades, LocalDateTime criadoEm, LocalDateTime atualizadoEm) {
}
