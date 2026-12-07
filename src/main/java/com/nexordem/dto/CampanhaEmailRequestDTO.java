package com.nexordem.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Campanha de e-mail. Sem {@code agendadoPara}, comeca a enviar na hora. Na pre-visualizacao, {@code indice}
 * escolhe qual destinatario empresta os dados (o primeiro, se vazio).
 */
public record CampanhaEmailRequestDTO(@NotNull @Valid FiltroDestinatariosDTO filtro, Long modeloId,
        @NotBlank @Size(max = 200) String assunto, @NotBlank @Size(max = 200_000) String corpoHtml,
        Boolean anexarCertificado, @Size(max = 5) List<UUID> anexos, LocalDateTime agendadoPara, Integer indice) {
}
