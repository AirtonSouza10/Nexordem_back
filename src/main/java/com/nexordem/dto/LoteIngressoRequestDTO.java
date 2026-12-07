package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record LoteIngressoRequestDTO(
        @NotBlank(message = "Informe o nome") @Size(max = 80, message = "Máximo de 80 caracteres") String nome,
        @NotNull(message = "Informe o valor") @DecimalMin(value = "0.00", message = "Valor inválido")
        @Digits(integer = 10, fraction = 2, message = "Valor inválido") BigDecimal valor,
        LocalDateTime inicioVigencia,
        LocalDateTime fimVigencia,
        @Positive(message = "A quantidade deve ser maior que zero") Integer quantidadeMaxima,
        Integer ordem) {
}
