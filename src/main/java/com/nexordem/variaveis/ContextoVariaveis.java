package com.nexordem.variaveis;

/** Onde um texto com variaveis e usado: define quais variaveis existem. */
public enum ContextoVariaveis {
    /** E-mails do mailing para um contato da lista. */
    MAILING_CONTATO,
    /** E-mails de um evento para quem tem inscricao (automaticos e comunicados). */
    EVENTO_INSCRICAO,
    /** E-mails de um evento para a equipe (palestrantes, organizacao): sem dados de inscricao. */
    EVENTO_EQUIPE,
    /** Textos sobre o evento sem destinatario definido (divulgacao). */
    EVENTO_GERAL,
    /** Certificados. */
    CERTIFICADO
}
