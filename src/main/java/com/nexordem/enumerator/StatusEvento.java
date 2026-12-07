package com.nexordem.enumerator;

public enum StatusEvento {
    RASCUNHO, PUBLICADO, INSCRICOES_ENCERRADAS, EM_ANDAMENTO, FINALIZADO, CANCELADO;

    /** Evento encerrado: nao aceita mais alteracoes de programacao. */
    public boolean isEncerrado() {
        return this == FINALIZADO || this == CANCELADO;
    }
}
