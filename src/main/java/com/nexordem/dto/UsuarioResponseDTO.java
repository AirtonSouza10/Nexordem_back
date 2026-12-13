package com.nexordem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.Perfil;

/**
 * Usuario da empresa. {@code perfil} e o perfil no sistema atual (formato antigo); {@code administrador} e
 * {@code acessos} trazem o acesso por sistema do hub.
 */
public record UsuarioResponseDTO(Long id, String nome, String email, Perfil perfil, boolean ativo,
        List<UnidadeResumoDTO> unidades, LocalDateTime criadoEm, LocalDateTime atualizadoEm, boolean administrador,
        List<Acesso> acessos) {

    /** Acesso a um sistema: codigo, nome, perfil e se esta ativo. */
    public record Acesso(String sistema, String nome, Perfil perfil, boolean ativo) {
    }
}
