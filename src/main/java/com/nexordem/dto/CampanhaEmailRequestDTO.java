package com.nexordem.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * Campanha de e-mail. Sem {@code agendadoPara}, comeca a enviar na hora. Na pre-visualizacao, {@code indice}
 * escolhe qual destinatario empresta os dados (o primeiro, se vazio).
 *
 * @param visual      feita no editor visual: {@code corpoHtml} e o documento completo compilado pelo editor
 * @param editorJson  estado do editor visual (para reabrir)
 * @param preHeader   texto de apoio que aparece ao lado do assunto (so no visual)
 * @param templateId  template da galeria usado como ponto de partida
 */
public record CampanhaEmailRequestDTO(@NotNull @Valid FiltroDestinatariosDTO filtro, Long modeloId,
        @NotBlank @Size(max = 200) String assunto, @NotBlank @Size(max = 500_000) String corpoHtml,
        Boolean anexarCertificado, @Size(max = 5) List<UUID> anexos, LocalDateTime agendadoPara, Integer indice,
        Boolean visual, JsonNode editorJson, @Size(max = 250) String preHeader, Long templateId) {
}
