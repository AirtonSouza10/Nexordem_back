package com.nexordem.dto;

import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Inscricao feita pela equipe do evento: pessoa ja cadastrada (pessoaId) ou dados de uma nova.
 * comprovanteAprovado dispensa o envio do comprovante de categoria (o organizador ja conferiu).
 */
public record InscricaoManualDTO(
        Long pessoaId,
        @Valid DadosParticipanteDTO participante,
        @NotNull(message = "Escolha a categoria") Long categoriaId,
        @Size(max = 30) String cupom,
        Map<Long, Object> respostas,
        Boolean comprovanteAprovado) {
}
