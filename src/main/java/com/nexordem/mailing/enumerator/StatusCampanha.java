package com.nexordem.mailing.enumerator;

/** Ciclo de vida da campanha do mailing. */
public enum StatusCampanha {
    RASCUNHO, AGENDADA, ENVIANDO, PAUSADA, CONCLUIDA, CONCLUIDA_COM_FALHAS, CANCELADA;

    /** Ainda pode mudar configuracao, destinatarios e conteudo. */
    public boolean editavel() {
        return this == RASCUNHO || this == AGENDADA;
    }

    /** Ja comecou o disparo (tem destinatarios congelados). */
    public boolean disparada() {
        return this == ENVIANDO || this == PAUSADA || this == CONCLUIDA || this == CONCLUIDA_COM_FALHAS
                || this == CANCELADA;
    }
}
