package com.nexordem.dto;

import java.util.List;

/** Aba "E-mails automaticos" do evento. */
public record EmailsAutomaticosEventoDTO(int lembreteDiasAntes, List<EmailAutomaticoDTO> itens) {
}
