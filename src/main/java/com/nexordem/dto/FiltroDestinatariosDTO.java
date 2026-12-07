package com.nexordem.dto;

import java.util.List;
import java.util.Set;

import com.nexordem.enumerator.GrupoDestinatario;

import jakarta.validation.constraints.Size;

/**
 * Quem recebe a campanha: a uniao dos grupos marcados (os de inscricao podem ser restritos a algumas
 * categorias) mais as pessoas escolhidas uma a uma.
 */
public record FiltroDestinatariosDTO(Set<GrupoDestinatario> grupos, @Size(max = 50) List<Long> categoriaIds,
        @Size(max = 5000) List<Long> inscricaoIds, @Size(max = 1000) List<Long> equipeIds) {
}
