package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nexordem.enumerator.OrigemInscricao;
import com.nexordem.enumerator.StatusComprovante;
import com.nexordem.enumerator.StatusInscricao;

public record InscricaoEventoResumoDTO(Long id, String codigo, Long pessoaId, String nome, String cpfMascarado,
        String email, String categoriaNome, StatusInscricao status, OrigemInscricao origem, BigDecimal valorFinal,
        boolean isento, boolean exigeComprovante, StatusComprovante comprovanteStatus, LocalDateTime dataInscricao) {
}
