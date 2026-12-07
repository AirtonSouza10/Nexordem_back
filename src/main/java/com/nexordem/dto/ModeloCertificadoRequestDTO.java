package com.nexordem.dto;

import com.nexordem.enumerator.OrientacaoCertificado;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ModeloCertificadoRequestDTO(Long unidadeId,
        @NotBlank(message = "Informe o nome") @Size(max = 150) String nome,
        @NotNull(message = "Informe a orientação") OrientacaoCertificado orientacao,
        @NotBlank(message = "Informe o HTML da frente") @Size(max = 200_000) String htmlConteudo,
        @Size(max = 200_000) String cssConteudo, @Size(max = 200_000) String versoHtml, Boolean ativo) {
}
