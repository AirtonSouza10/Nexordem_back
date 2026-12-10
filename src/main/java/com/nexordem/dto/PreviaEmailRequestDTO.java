package com.nexordem.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Pre-visualizacao: com o codigo de uma inscricao usa os dados reais dela; sem, dados de exemplo com o logotipo
 * da unidade informada (nula = o geral do cliente).
 */
public record PreviaEmailRequestDTO(
        @NotNull(message = "Informe o assunto") @Size(max = 200) String assunto,
        @NotNull(message = "Informe o texto") @Size(max = 1048576) String corpoHtml,
        @Size(max = 20) String codigoInscricao, Long unidadeId,
        /** Modelo do editor visual: documento completo, sem o layout padrao. */
        Boolean visual) {
}
