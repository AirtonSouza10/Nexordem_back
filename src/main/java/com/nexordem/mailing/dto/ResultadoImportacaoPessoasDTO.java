package com.nexordem.mailing.dto;

/** Contagem da importacao de pessoas (na previa, o que aconteceria). */
public record ResultadoImportacaoPessoasDTO(int encontradas, int semEmail, int emailInvalido, int suprimidas,
        int novos, int atualizados, int ignorados) {
}
