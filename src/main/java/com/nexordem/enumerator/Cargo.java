package com.nexordem.enumerator;

import java.util.EnumSet;
import java.util.Set;

public enum Cargo {
    PRESIDENTE,
    VICE_PRESIDENTE,
    SECRETARIO_GERAL,
    SECRETARIO_ADJUNTO,
    MEMBRO,
    ESTUDANTE,
    OUVINTE;

    public static final Set<Cargo> DIRETORIA = EnumSet.of(PRESIDENTE, VICE_PRESIDENTE, SECRETARIO_GERAL, SECRETARIO_ADJUNTO);

    public boolean isDiretoria() {
        return DIRETORIA.contains(this);
    }
}
