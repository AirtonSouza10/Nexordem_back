package com.nexordem.enumerator;

/** Papel do usuario logado em um evento. A ordem importa: cada papel inclui os seguintes. */
public enum PapelEvento {
    GESTAO, ORGANIZADOR, CHECKIN;

    public boolean inclui(PapelEvento outro) {
        return this.ordinal() <= outro.ordinal();
    }
}
