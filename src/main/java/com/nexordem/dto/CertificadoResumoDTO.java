package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.StatusCertificado;

public record CertificadoResumoDTO(Long id, String codigo, StatusCertificado status, int versao, int cargaHoraria,
        LocalDateTime emitidoEm, LocalDateTime enviadoPorEmailEm, String motivoRevogacao) {
}
