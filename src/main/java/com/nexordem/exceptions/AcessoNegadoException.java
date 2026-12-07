package com.nexordem.exceptions;

/** Usuario autenticado tentando acessar dados fora do seu escopo (HTTP 403). */
public class AcessoNegadoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AcessoNegadoException(String mensagem) {
        super(mensagem);
    }
}
