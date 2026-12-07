package com.nexordem.dto;

/** enfileirados = e-mails postos na fila; semEmail = pessoas sem e-mail (ou sem modelo ativo). */
public record ResultadoEnvioCertificadosDTO(int enfileirados, int semEmail) {
}
