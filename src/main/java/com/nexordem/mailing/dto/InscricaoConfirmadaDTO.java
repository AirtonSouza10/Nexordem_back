package com.nexordem.mailing.dto;

/** Resultado da confirmacao pelo link: lista e categoria em que a pessoa entrou. */
public record InscricaoConfirmadaDTO(String unidadeNome, String emailMascarado, String categoriaNome) {
}
