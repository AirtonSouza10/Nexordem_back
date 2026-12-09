package com.nexordem.mailing.dto;

import java.util.List;

import com.nexordem.mailing.enumerator.AcaoDuplicado;
import com.nexordem.mailing.enumerator.BaseLegalLgpd;

import jakarta.validation.constraints.NotNull;

/**
 * Pessoas do proprio sistema: integrantes (aprovados) das comissoes e/ou inscritos (nao cancelados) nos eventos
 * informados; {@code tipos} filtra pelo tipo de pessoa. So com tipos, considera as pessoas ligadas a unidade.
 */
public record ImportarPessoasDTO(
        @NotNull Long unidadeId,
        @NotNull(message = "Escolha a categoria de destino") Long categoriaId,
        List<Long> comissaoIds,
        List<String> tipos,
        List<Long> eventoIds,
        @NotNull AcaoDuplicado acaoDuplicado,
        @NotNull(message = "Informe a base legal (LGPD)") BaseLegalLgpd baseLegalLgpd) {
}
