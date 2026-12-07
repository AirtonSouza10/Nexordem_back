package com.nexordem.dto;

import com.nexordem.enumerator.OrientacaoCertificado;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Pre-visualizacao de um modelo (ainda nao salvo) com dados de exemplo. */
public record PreviaCertificadoRequestDTO(OrientacaoCertificado orientacao,
        @NotBlank(message = "Informe o HTML da frente") @Size(max = 200_000) String htmlConteudo,
        @Size(max = 200_000) String cssConteudo, @Size(max = 200_000) String versoHtml, boolean verso) {
}
