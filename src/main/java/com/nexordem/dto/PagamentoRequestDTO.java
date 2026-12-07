package com.nexordem.dto;

import java.math.BigDecimal;

import com.nexordem.enumerator.FormaPagamento;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Pagamento registrado pela equipe; ja entra confirmado. */
public record PagamentoRequestDTO(
        @NotNull(message = "Informe o valor") @DecimalMin(value = "0.00", message = "Valor inválido")
        @Digits(integer = 10, fraction = 2, message = "Valor inválido") BigDecimal valor,
        @NotNull(message = "Informe a forma de pagamento") FormaPagamento forma,
        @Size(max = 500, message = "Máximo de 500 caracteres") String observacao) {
}
