package com.nexordem.hub;

/**
 * Empresa de uma acao feita sem login (formularios publicos, links de e-mail). A auditoria usa este valor quando
 * nao ha usuario logado. Os fluxos publicos marcam a empresa assim que a descobrem (pela unidade ou pelo evento);
 * {@link LimpezaEmpresaDaAcaoFilter} apaga a marca no fim de cada requisicao.
 */
public final class EmpresaDaAcaoPublica {

    private static final ThreadLocal<Long> ATUAL = new ThreadLocal<>();

    private EmpresaDaAcaoPublica() {
    }

    public static void marcar(Long empresaId) {
        if (empresaId == null) {
            ATUAL.remove();
        } else {
            ATUAL.set(empresaId);
        }
    }

    /** Empresa marcada para a acao publica em andamento, ou nula. */
    public static Long atual() {
        return ATUAL.get();
    }

    public static void limpar() {
        ATUAL.remove();
    }
}
