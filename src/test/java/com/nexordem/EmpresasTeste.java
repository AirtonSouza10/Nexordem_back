package com.nexordem;

import com.nexordem.entidade.Empresa;

/** Referencias as empresas dos testes. A OAB/DF (id 1) e criada pela migration V31. */
public final class EmpresasTeste {

    private EmpresasTeste() {
    }

    /** Referencia (sem carregar) a OAB/DF, para ligar unidades e usuarios criados direto pelo repositorio. */
    public static Empresa oabdf() {
        Empresa e = new Empresa();
        e.setId(Empresa.ID_OABDF);
        return e;
    }
}
