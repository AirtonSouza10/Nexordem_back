package com.nexordem.dto;

import java.time.LocalDateTime;

/** Certificado que o proprio participante pode baixar (consulta por codigo da inscricao + CPF). */
public record CertificadoParticipanteDTO(String codigo, String tipo, String funcao, String eventoTitulo,
        String cargaHoraria, LocalDateTime emitidoEm) {
}
