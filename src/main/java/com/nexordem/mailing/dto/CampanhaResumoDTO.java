package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

import com.nexordem.mailing.enumerator.StatusCampanha;
import com.nexordem.mailing.enumerator.TipoDestinatario;

public record CampanhaResumoDTO(Long id, Long unidadeId, String nome, String assunto, StatusCampanha status,
        TipoDestinatario tipoDestinatario, LocalDateTime agendadaPara, LocalDateTime iniciadaEm,
        LocalDateTime concluidaEm, int totalDestinatarios, int totalEnviados, int totalFalhas, int totalIgnorados,
        boolean rastrearAberturas, boolean rastrearCliques, int totalAberturas, int totalCliques,
        LocalDateTime criadoEm, LocalDateTime atualizadoEm) {
}
