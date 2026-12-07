package com.nexordem.dto;

import java.util.List;

/** Resultado do filtro: quem recebe e quem fica de fora (com o motivo). */
public record DestinatariosCampanhaDTO(List<DestinatarioCampanhaDTO> destinatarios, int recebem, int ignorados) {
}
