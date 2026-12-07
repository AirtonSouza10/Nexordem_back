package com.nexordem.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/** Marca (presente=true) ou desmarca a presenca de varias inscricoes numa sessao, por exemplo a partir da lista assinada. */
public record PresencaLoteDTO(Long sessaoId, @NotEmpty @Size(max = 1000) List<Long> inscricaoIds, boolean presente) {
}
