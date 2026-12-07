package com.nexordem.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Pre-visualizacao: com o codigo de uma inscricao usa os dados reais dela; sem, dados de exemplo. */
public record PreviaEmailRequestDTO(
        @NotNull(message = "Informe o assunto") @Size(max = 200) String assunto,
        @NotNull(message = "Informe o texto") @Size(max = 100000) String corpoHtml,
        @Size(max = 20) String codigoInscricao) {
}
