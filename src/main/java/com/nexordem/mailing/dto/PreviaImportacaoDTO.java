package com.nexordem.mailing.dto;

import java.util.List;

public record PreviaImportacaoDTO(int total, int novos, int atualizar, int ignorados, int erros,
        List<String> categoriasNovas, List<LinhaImportacaoDTO> linhas) {
}
