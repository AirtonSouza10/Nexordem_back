package com.nexordem.dto;

import com.nexordem.enumerator.StatusDiretoria;

public record ComissaoResponseDTO(Long id, Long unidadeId, String unidadeNome, String nome, String descricao,
        StatusDiretoria statusDiretoria, boolean statusDiretoriaManual, boolean ativo, ContagemComissaoDTO contagem) {
}
