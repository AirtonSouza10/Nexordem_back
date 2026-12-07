package com.nexordem.dto;

import java.util.Set;

import com.nexordem.enumerator.Cargo;

public record TipoPessoaDTO(Long id, String codigo, String nome, Cargo cargoPadrao, boolean permiteDiretoria,
        boolean publico, boolean sistema, boolean ativo, boolean exigeOab, Set<Cargo> cargosPermitidos,
        long pessoas) {
}
