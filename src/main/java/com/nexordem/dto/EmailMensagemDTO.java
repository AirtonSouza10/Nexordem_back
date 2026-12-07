package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.enumerator.StatusEmail;

public record EmailMensagemDTO(Long id, Long inscricaoId, FinalidadeEmail finalidade, String destinatario,
        String nomeDestinatario, String assunto, StatusEmail status, int tentativas, String erro,
        LocalDateTime enviadoEm, LocalDateTime criadoEm) {
}
