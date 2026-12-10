package com.nexordem.mailing.dto;

import java.util.List;

/** Resultado das checagens. podeEnviar = nenhum ERRO. textoPlano: versao texto gerada automaticamente. */
public record VerificacaoEmailDTO(boolean podeEnviar, List<ChecagemEmailDTO> itens, int tamanhoBytes,
        String textoPlano) {
}
