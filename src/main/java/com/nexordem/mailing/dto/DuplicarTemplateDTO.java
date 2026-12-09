package com.nexordem.mailing.dto;

import jakarta.validation.constraints.Size;

/** Duplicar: unidade de destino (nulo = global, so SUPER_ADMIN) e nome opcional. */
public record DuplicarTemplateDTO(Long unidadeId, @Size(max = 120) String nome) {
}
