package com.nexordem.dto;

public record CategoriaParticipanteDTO(Long id, String codigo, String nome, String descricao, boolean exigeComprovante,
        boolean ativo, int ordem) {
}
