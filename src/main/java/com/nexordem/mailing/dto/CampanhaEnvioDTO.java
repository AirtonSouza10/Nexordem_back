package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

import com.nexordem.mailing.enumerator.StatusEnvioCampanha;

public record CampanhaEnvioDTO(Long id, Long contatoId, String email, String nome, StatusEnvioCampanha status,
        int tentativas, String erro, LocalDateTime enviadoEm, LocalDateTime abertoEm, int totalAberturas,
        LocalDateTime clicadoEm, int totalCliques, LocalDateTime descadastradoEm, LocalDateTime bounceEm) {
}
