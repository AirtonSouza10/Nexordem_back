package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record LoteIngressoDTO(Long id, Long eventoId, String nome, BigDecimal valor, LocalDateTime inicioVigencia,
        LocalDateTime fimVigencia, Integer quantidadeMaxima, int ordem, long vendidos, boolean vigenteAgora) {
}
