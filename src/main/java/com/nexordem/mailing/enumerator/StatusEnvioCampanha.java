package com.nexordem.mailing.enumerator;

/** Situacao de cada destinatario da campanha. */
public enum StatusEnvioCampanha {
    PENDENTE, ENVIADO, FALHA,
    /** descadastrado, bounce, invalido ou na lista de supressao (no disparo ou antes de chegar a vez) */
    IGNORADO_SUPRESSAO,
    /** mesmo e-mail ja estava na lista */
    IGNORADO_DUPLICADO,
    /** campanha cancelada antes de chegar a vez */
    CANCELADO
}
