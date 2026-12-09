package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotNull;

/** @param agendadaPara horario de Brasilia */
public record AgendarCampanhaDTO(@NotNull LocalDateTime agendadaPara) {
}
