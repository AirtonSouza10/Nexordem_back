package com.nexordem.variaveis.dto;

import java.util.List;

import com.nexordem.variaveis.ContextoVariaveis;
import com.nexordem.variaveis.GrupoVariavel;

/**
 * Variaveis de um contexto, agrupadas para o menu. toleradas: aceitas no texto sem aparecer no menu.
 */
public record VariaveisContextoDTO(ContextoVariaveis contexto, List<Grupo> grupos, List<String> toleradas,
        List<String> formatacoes) {

    public record Grupo(GrupoVariavel grupo, String rotulo, List<VariavelDTO> variaveis) {
    }
}
