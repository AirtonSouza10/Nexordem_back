package com.nexordem.dto;

import java.util.List;

import com.nexordem.enumerator.TipoPergunta;

public record PerguntaFormularioDTO(Long id, String rotulo, TipoPergunta tipo, List<String> opcoes,
        boolean obrigatoria, int ordem) {
}
