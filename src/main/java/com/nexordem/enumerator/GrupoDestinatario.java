package com.nexordem.enumerator;

/** Grupos de pessoas do evento que podem receber uma campanha. */
public enum GrupoDestinatario {
    /** Inscricoes confirmadas. */
    CONFIRMADOS,
    PENDENTES_PAGAMENTO,
    PENDENTES_APROVACAO,
    LISTA_ESPERA,
    /** Confirmados com alguma presenca. */
    PRESENTES,
    /** Confirmados sem nenhuma presenca. */
    AUSENTES,
    /** Confirmados com a frequencia minima. */
    ELEGIVEIS_CERTIFICADO,
    /** Quem ja tem certificado valido (participantes e equipe). */
    COM_CERTIFICADO,
    /** Toda a equipe, menos quem so faz check-in. */
    EQUIPE,
    PALESTRANTES
}
