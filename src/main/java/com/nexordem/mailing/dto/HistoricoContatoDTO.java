package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

import com.nexordem.mailing.enumerator.StatusEnvioCampanha;

/** Uma campanha que o contato recebeu (ficha do contato). */
public record HistoricoContatoDTO(Long campanhaId, String campanha, String assunto, StatusEnvioCampanha status,
        LocalDateTime enviadoEm, LocalDateTime abertoEm, int totalAberturas, LocalDateTime clicadoEm,
        int totalCliques, LocalDateTime descadastradoEm, LocalDateTime bounceEm) {
}
