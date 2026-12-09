package com.nexordem.mailing.dto;

import java.time.LocalDateTime;
import java.util.List;

/** O que pode ser escolhido para importar pessoas da unidade. */
public record OpcoesImportarPessoasDTO(List<Opcao> comissoes, List<Evento> eventos, List<Tipo> tipos) {

    public record Opcao(Long id, String nome, long pessoas) {
    }

    public record Evento(Long id, String titulo, LocalDateTime inicio, long inscritos) {
    }

    public record Tipo(String codigo, String nome) {
    }
}
