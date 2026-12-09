package com.nexordem.dto;

import jakarta.validation.constraints.Pattern;

/**
 * Preferencias de interface do usuario. No PATCH, campos nulos mantem o valor atual.
 *
 * @param sidebarRecolhida menu lateral recolhido (so icones)
 * @param tema             CLARO, ESCURO ou SISTEMA
 */
public record PreferenciasUsuarioDTO(Boolean sidebarRecolhida,
        @Pattern(regexp = "CLARO|ESCURO|SISTEMA", message = "Tema inválido") String tema) {

    public static final PreferenciasUsuarioDTO PADRAO = new PreferenciasUsuarioDTO(false, "CLARO");

    /** Aplica sobre este os campos nao nulos de {@code alteracoes}. */
    public PreferenciasUsuarioDTO mesclar(PreferenciasUsuarioDTO alteracoes) {
        return new PreferenciasUsuarioDTO(
                alteracoes.sidebarRecolhida() != null ? alteracoes.sidebarRecolhida() : sidebarRecolhida,
                alteracoes.tema() != null ? alteracoes.tema() : tema);
    }
}
