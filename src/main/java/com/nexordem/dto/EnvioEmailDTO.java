package com.nexordem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.StatusEnvioEmail;

/** Campanha com os numeros do envio (contados na fila) e quem ficou de fora. */
public record EnvioEmailDTO(Long id, String assunto, String corpoHtml, FiltroDestinatariosDTO filtro,
        StatusEnvioEmail status, LocalDateTime agendadoPara, boolean anexarCertificado, List<AnexoCampanhaDTO> anexos,
        int totalDestinatarios, long pendentes, long enviados, long falhas, long cancelados,
        List<Ignorado> ignorados, String criadoPor, LocalDateTime criadoEm, LocalDateTime iniciadoEm,
        LocalDateTime concluidoEm, boolean visual, String preHeader) {

    public record Ignorado(String nome, String motivo) {
    }
}
