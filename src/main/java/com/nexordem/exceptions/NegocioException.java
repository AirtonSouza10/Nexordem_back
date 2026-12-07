package com.nexordem.exceptions;

import lombok.Getter;

/** Violacao de regra de negocio (HTTP 400 ou 409). */
@Getter
public class NegocioException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String codigo;

    public NegocioException(String codigo, String mensagem) {
        super(mensagem);
        this.codigo = codigo;
    }
}
