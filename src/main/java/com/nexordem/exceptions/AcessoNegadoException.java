package com.nexordem.exceptions;

/** Usuario autenticado tentando acessar dados fora do seu escopo (HTTP 403). */
public class AcessoNegadoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Codigo do erro na resposta (padrao: ACESSO_NEGADO). */
    private final String codigo;

    public AcessoNegadoException(String mensagem) {
        this("ACESSO_NEGADO", mensagem);
    }

    public AcessoNegadoException(String codigo, String mensagem) {
        super(mensagem);
        this.codigo = codigo;
    }

    public String getCodigo() {
        return codigo;
    }
}
