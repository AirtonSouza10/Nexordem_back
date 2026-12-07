package com.nexordem.dto;

import com.nexordem.enumerator.StatusDiretoria;

/** automatico=true volta ao calculo automatico; caso contrario fixa o status informado. */
public record StatusDiretoriaRequestDTO(boolean automatico, StatusDiretoria statusDiretoria) {
}
