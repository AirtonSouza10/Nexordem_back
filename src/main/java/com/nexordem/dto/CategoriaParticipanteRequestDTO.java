package com.nexordem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** codigo so e usado na criacao (depois fica fixo). */
public record CategoriaParticipanteRequestDTO(
        @Pattern(regexp = "^([A-Z][A-Z0-9_]{1,29})?$", message = "Use letras maiúsculas, números e _ (ex.: PROFESSOR)") String codigo,
        @NotBlank(message = "Informe o nome") @Size(max = 80, message = "Máximo de 80 caracteres") String nome,
        @Size(max = 300, message = "Máximo de 300 caracteres") String descricao,
        Boolean exigeComprovante,
        Integer ordem) {
}
