package com.nexordem.dto;

import com.nexordem.enumerator.FuncaoEquipe;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record EquipeEventoRequestDTO(
        @NotNull(message = "Escolha a pessoa") Long pessoaId,
        Long sessaoId,
        @NotNull(message = "Informe a função") FuncaoEquipe funcao,
        @Size(max = 100, message = "Máximo de 100 caracteres") String funcaoDescricao,
        @Size(max = 5000, message = "Máximo de 5000 caracteres") String miniCurriculo,
        Boolean exibirNaPaginaPublica,
        Integer ordem) {
}
