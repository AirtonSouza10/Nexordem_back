package com.nexordem.mailing.dto;

/** Situacao: NOVO, ATUALIZAR, IGNORAR ou ERRO. */
public record LinhaImportacaoDTO(int linha, String nome, String email, String categoria, String situacao,
        String mensagem) {
}
