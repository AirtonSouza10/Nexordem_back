package com.nexordem.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;

public record ImportarRegrasDTO(@NotEmpty(message = "Escolha ao menos uma regra") List<Long> regraIds) {
}
