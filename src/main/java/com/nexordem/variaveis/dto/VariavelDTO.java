package com.nexordem.variaveis.dto;

import java.util.List;

import com.nexordem.variaveis.GrupoVariavel;
import com.nexordem.variaveis.TipoVariavel;

/**
 * Variavel do menu dos editores. formatacoes: sugestoes prontas para o tipo, com o resultado no exemplo.
 */
public record VariavelDTO(String chave, String rotulo, String descricao, TipoVariavel tipo, GrupoVariavel grupo,
        String exemplo, boolean bruta, List<FormatacaoDTO> formatacoes) {

    /** expressao: o que vai depois do "|", ex.: data:"dd/MM/yyyy". exemplo: o valor de exemplo assim formatado. */
    public record FormatacaoDTO(String expressao, String rotulo, String exemplo) {
    }
}
