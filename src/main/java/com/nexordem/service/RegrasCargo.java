package com.nexordem.service;

import java.util.stream.Collectors;

import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.TipoPessoa;
import com.nexordem.enumerator.Cargo;
import com.nexordem.exceptions.NegocioException;

/**
 * Regras de compatibilidade entre tipo de pessoa e cargo (secao 3 da especificacao), agora vindas do cadastro
 * de tipos: cada tipo tem um cargo padrao (Membro, Estudante ou Ouvinte) e pode ou nao ocupar a diretoria.
 * Cargos de diretoria e MEMBRO exigem OAB informada.
 */
public final class RegrasCargo {

    private RegrasCargo() {
    }

    public static void validar(Pessoa pessoa, Cargo cargo) {
        validar(pessoa.getTipo(), pessoa.getOabNumero(), cargo);
    }

    public static void validar(TipoPessoa tipo, String oabNumero, Cargo cargo) {
        if (!tipo.cargosPermitidos().contains(cargo)) {
            String possiveis = tipo.cargosPermitidos().stream().map(RegrasCargo::nome).collect(Collectors.joining(", "));
            throw new NegocioException("CARGO_INCOMPATIVEL",
                    "Para o tipo " + tipo.getNome() + ", os cargos possíveis são: " + possiveis + ".");
        }
        if ((cargo == Cargo.MEMBRO || cargo.isDiretoria()) && (oabNumero == null || oabNumero.isBlank())) {
            throw new NegocioException("OAB_OBRIGATORIA",
                    "Para cargo de diretoria ou de membro, informe a OAB da pessoa.");
        }
    }

    private static String nome(Cargo c) {
        return switch (c) {
            case PRESIDENTE -> "Presidente";
            case VICE_PRESIDENTE -> "Vice-Presidente";
            case SECRETARIO_GERAL -> "Secretário(a)-Geral";
            case SECRETARIO_ADJUNTO -> "Secretário(a) Adjunto(a)";
            case MEMBRO -> "Membro";
            case ESTUDANTE -> "Estudante";
            case OUVINTE -> "Ouvinte";
        };
    }
}
