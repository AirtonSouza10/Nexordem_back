package com.nexordem.exceptions;

import java.util.List;

/** Formato padrao de erro da API: {codigo, mensagem, campos[]}. */
public record ErroResponse(String codigo, String mensagem, List<CampoErro> campos) {

    public record CampoErro(String campo, String mensagem) {
    }

    public static ErroResponse of(String codigo, String mensagem) {
        return new ErroResponse(codigo, mensagem, List.of());
    }
}
