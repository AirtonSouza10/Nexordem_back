package com.nexordem.dto;

import java.math.BigDecimal;
import java.util.List;

import com.nexordem.enumerator.TipoDesconto;

/** Resultado do calculo de preco; o mesmo formato vai salvo na inscricao (regrasAplicadas). */
public record ResultadoPrecoDTO(BigDecimal valorBase, Long loteId, String loteNome, List<Desconto> descontos,
        BigDecimal valorDesconto, BigDecimal valorFinal, boolean isento, boolean exigeComprovante,
        boolean cupomInvalido) {

    public record Desconto(Long regraId, String nome, TipoDesconto tipo, BigDecimal valorRegra,
            BigDecimal valorDesconto) {
    }
}
