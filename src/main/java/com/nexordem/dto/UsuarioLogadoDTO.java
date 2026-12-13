package com.nexordem.dto;

import java.util.List;

import com.nexordem.enumerator.PapelPlataforma;
import com.nexordem.enumerator.Perfil;

/**
 * Usuario logado. perfil: o perfil no sistema atual (mantido para o front de antes do hub). papel, empresa e
 * sistemas vieram com o hub (Fase 3).
 */
public record UsuarioLogadoDTO(Long id, String nome, String email, Perfil perfil, List<UnidadeResumoDTO> unidades,
        PreferenciasUsuarioDTO preferencias, PapelPlataforma papel, EmpresaResumo empresa,
        List<SistemaLiberado> sistemas) {

    /** Empresa do usuario (nula para o administrador master). */
    public record EmpresaResumo(Long id, String nome, String nomeExibicao, String slug, String logotipoUrl) {
    }

    /** Sistema liberado para o usuario, com o perfil dele ali. */
    public record SistemaLiberado(String codigo, String nome, String descricaoCurta, String icone, String cor,
            String rotaEntrada, Perfil perfil) {
    }
}
