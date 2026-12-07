package com.nexordem.dto;

import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.StatusContato;

import jakarta.validation.constraints.Size;

/** Dados opcionais na aprovacao: permite ajustar o cargo pedido antes de aprovar. */
public record AprovacaoDTO(
        Cargo cargo,
        StatusContato statusContato,
        @Size(max = 2000, message = "Máximo de 2000 caracteres") String observacoes) {
}
