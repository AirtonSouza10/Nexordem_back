package com.nexordem.dto;

import com.nexordem.enumerator.MetodoPresenca;

import jakarta.validation.constraints.Size;

/** Check-in pelo codigo lido no QR code (ou digitado) ou pela inscricao escolhida na busca. */
public record CheckinRequestDTO(@Size(max = 60) String codigo, Long inscricaoId, Long sessaoId,
        MetodoPresenca metodo) {
}
