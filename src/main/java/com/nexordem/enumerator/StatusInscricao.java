package com.nexordem.enumerator;

import java.util.Set;

public enum StatusInscricao {
    PENDENTE_PAGAMENTO, PENDENTE_APROVACAO, CONFIRMADA, LISTA_ESPERA, CANCELADA, RECUSADA;

    /** Situacoes que ocupam vaga no evento. */
    public static final Set<StatusInscricao> OCUPAM_VAGA = Set.of(PENDENTE_PAGAMENTO, PENDENTE_APROVACAO, CONFIRMADA);

    public boolean isAtiva() {
        return this != CANCELADA && this != RECUSADA;
    }
}
