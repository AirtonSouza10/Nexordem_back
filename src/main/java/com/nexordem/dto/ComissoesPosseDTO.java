package com.nexordem.dto;

import java.util.List;

/**
 * Comissoes em que o inscrito toma posse (um termo por comissao) e as que podem ser escolhidas: as ativas da
 * unidade do evento, com o cargo da pessoa quando ela tem vinculo aprovado (sugestao).
 */
public record ComissoesPosseDTO(List<Item> selecionadas, List<Item> opcoes) {

    public record Item(Long comissaoId, String nome, String cargo, boolean vinculoAprovado) {
    }
}
