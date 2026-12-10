package com.nexordem.mailing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Configuracao do formulario publico de inscricao na lista. {@code link}: endereco publico (so leitura). */
public record FormularioMailingDTO(Long unidadeId, Boolean ativo,
        @NotBlank @Size(max = 150) String titulo, @Size(max = 600) String texto, Long categoriaPadraoId,
        Boolean permitirEscolher, String link) {
}
