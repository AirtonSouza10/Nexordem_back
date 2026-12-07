package com.nexordem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.StatusEmissao;

public record EmissaoCertificadosDTO(Long id, StatusEmissao status, int total, int processados, int emitidos,
        int falhas, List<Erro> erros, boolean enviarEmail, LocalDateTime criadoEm, LocalDateTime concluidaEm) {

    public record Erro(String nome, String mensagem) {
    }
}
