package com.nexordem.mailing.dto;

import java.util.List;

/** Um problema encontrado no e-mail. ERRO bloqueia o envio; ALERTA so avisa. exemplos: onde aparece. */
public record ChecagemEmailDTO(Nivel nivel, String codigo, String mensagem, List<String> exemplos) {

    public enum Nivel {
        ERRO, ALERTA
    }
}
