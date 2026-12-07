package com.nexordem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.PapelEvento;
import com.nexordem.enumerator.StatusEvento;

/**
 * Cabecalho da tela de check-in. Evento sem sessoes: a presenca e no evento todo (sessoes vazia).
 * sessaoSugerida: a sessao em andamento agora, ou a proxima do dia.
 */
public record PainelCheckinDTO(Long eventoId, String titulo, StatusEvento status, PapelEvento papel,
        boolean aceitaCheckin, long confirmadas, long presentesEvento, List<Sessao> sessoes, Long sessaoSugerida,
        int frequenciaMinima) {

    public record Sessao(Long id, String titulo, LocalDateTime inicio, LocalDateTime fim, String local,
            int cargaHoraria, long presentes) {
    }
}
