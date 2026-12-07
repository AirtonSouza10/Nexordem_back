package com.nexordem.dto;

import com.nexordem.enumerator.SituacaoCheckin;

public record ResultadoCheckinDTO(SituacaoCheckin situacao, String mensagem, ParticipantePresencaDTO participante) {
}
