package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.MetodoPresenca;
import com.nexordem.enumerator.StatusInscricao;

/** Inscrito na tela de presenca: situacao na sessao escolhida e frequencia no evento (0 a 100). */
public record ParticipantePresencaDTO(Long inscricaoId, String codigo, String nome, String cpfMascarado,
        String categoriaNome, StatusInscricao status, Long presencaId, LocalDateTime presencaEm,
        MetodoPresenca metodo, String registradoPor, int frequencia) {
}
