package com.nexordem.mailing.dto;

public record CategoriaContatoDTO(Long id, Long unidadeId, String nome, String descricao, String cor, boolean ativo,
        long totalAtivos, long totalContatos) {
}
