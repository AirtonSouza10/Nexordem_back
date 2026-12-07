package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nexordem.enumerator.FormaPagamento;
import com.nexordem.enumerator.StatusPagamento;

public record PagamentoDTO(Long id, BigDecimal valor, FormaPagamento forma, StatusPagamento status,
        boolean temComprovante, boolean enviadoPeloParticipante, String confirmadoPorNome, LocalDateTime confirmadoEm,
        String observacao, LocalDateTime criadoEm) {
}
