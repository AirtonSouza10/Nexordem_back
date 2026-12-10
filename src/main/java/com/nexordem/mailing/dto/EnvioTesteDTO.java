package com.nexordem.mailing.dto;

import java.util.List;

/** enviadosPara: enderecos colocados na fila; verificacao: checagens do e-mail (o teste sai mesmo com alertas). */
public record EnvioTesteDTO(List<String> enviadosPara, VerificacaoEmailDTO verificacao) {
}
