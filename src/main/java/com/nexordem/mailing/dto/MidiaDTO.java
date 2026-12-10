package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

/** url: endereco absoluto e publico, pronto para ir no e-mail. */
public record MidiaDTO(Long id, Long unidadeId, String nomeArquivo, String url, int largura, int altura,
        long tamanhoBytes, String tipo, LocalDateTime criadoEm) {
}
