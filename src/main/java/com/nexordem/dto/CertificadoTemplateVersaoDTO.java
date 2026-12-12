package com.nexordem.dto;

import java.time.LocalDateTime;

/** Versao salva de um template de certificado. */
public record CertificadoTemplateVersaoDTO(int versao, LocalDateTime criadoEm, Long criadoPor) {
}
