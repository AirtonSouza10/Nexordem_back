package com.nexordem.enumerator;

/** Para que serve um modelo de e-mail. Os automaticos usam o modelo ativo da finalidade. */
public enum FinalidadeEmail {
    INSCRICAO_RECEBIDA, CONFIRMACAO_INSCRICAO, PAGAMENTO_CONFIRMADO, VAGA_LIBERADA, LEMBRETE, CANCELAMENTO,
    CERTIFICADO, COMUNICADO, PERSONALIZADO,
    /** E-mails do modulo de Mailing (envios de teste e campanhas). */
    MAILING
}
