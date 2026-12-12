package com.nexordem.mailing.enumerator;

/**
 * Onde o template e usado. MAILING: campanhas do mailing. EVENTO_TRANSACIONAL: e-mails automaticos dos eventos
 * (sem descadastro, com rodape institucional). EVENTO_DIVULGACAO: divulgacao de eventos (regras do mailing).
 */
public enum EscopoTemplate {
    MAILING, EVENTO_TRANSACIONAL, EVENTO_DIVULGACAO
}
