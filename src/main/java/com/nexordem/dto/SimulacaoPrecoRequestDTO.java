package com.nexordem.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Simulacao do preco no painel. comissaoId simula alguem integrante daquela comissao; cpf testa listas de CPF.
 * dataReferencia vazia = agora.
 */
public record SimulacaoPrecoRequestDTO(
        @NotNull(message = "Escolha a categoria") Long categoriaId,
        @Size(max = 30) String cupom,
        @Size(max = 14) String cpf,
        Long comissaoId,
        LocalDateTime dataReferencia) {
}
