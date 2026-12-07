package com.nexordem.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record ConfiguracaoEmailEventoDTO(boolean inscricaoRecebida, boolean confirmacao, boolean pagamentoConfirmado,
        boolean vagaLiberada, boolean cancelamento, boolean lembrete,
        @Min(value = 1, message = "De 1 a 30 dias") @Max(value = 30, message = "De 1 a 30 dias") int lembreteDiasAntes) {
}
