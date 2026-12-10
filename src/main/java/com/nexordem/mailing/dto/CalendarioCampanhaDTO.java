package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

import com.nexordem.mailing.enumerator.StatusCampanha;

/** Campanha no calendario: {@code data} e o agendamento, ou o inicio do envio para as ja disparadas. */
public record CalendarioCampanhaDTO(Long id, String nome, String assunto, StatusCampanha status, LocalDateTime data,
        int totalDestinatarios) {
}
