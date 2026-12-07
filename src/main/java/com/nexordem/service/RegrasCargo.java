package com.nexordem.service;

import com.nexordem.entidade.Pessoa;
import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.TipoPessoa;
import com.nexordem.exceptions.NegocioException;

/**
 * Regras de compatibilidade entre tipo de pessoa e cargo (secao 3 da especificacao):
 * <ul>
 * <li>Cargos de diretoria e MEMBRO exigem ADVOGADO com OAB informada.</li>
 * <li>ESTUDANTE so pode ter cargo ESTUDANTE.</li>
 * <li>MEMBRO_OUVINTE so pode ter cargo OUVINTE.</li>
 * </ul>
 */
public final class RegrasCargo {

    private RegrasCargo() {
    }

    public static void validar(Pessoa pessoa, Cargo cargo) {
        validar(pessoa.getTipo(), pessoa.getOabNumero(), cargo);
    }

    public static void validar(TipoPessoa tipo, String oabNumero, Cargo cargo) {
        switch (tipo) {
            case ADVOGADO -> {
                if (cargo != Cargo.MEMBRO && !cargo.isDiretoria()) {
                    throw new NegocioException("CARGO_INCOMPATIVEL",
                            "Advogado só pode ocupar cargo de diretoria ou de membro.");
                }
                if (oabNumero == null || oabNumero.isBlank()) {
                    throw new NegocioException("OAB_OBRIGATORIA",
                            "Para cargo de diretoria ou de membro, informe a OAB do advogado.");
                }
            }
            case ESTUDANTE -> {
                if (cargo != Cargo.ESTUDANTE) {
                    throw new NegocioException("CARGO_INCOMPATIVEL", "Estudante só pode ter o cargo Estudante.");
                }
            }
            case MEMBRO_OUVINTE -> {
                if (cargo != Cargo.OUVINTE) {
                    throw new NegocioException("CARGO_INCOMPATIVEL", "Membro ouvinte só pode ter o cargo Ouvinte.");
                }
            }
        }
    }
}
