package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nexordem.enumerator.ModalidadeEvento;
import com.nexordem.enumerator.PapelEvento;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.TipoEvento;

public record EventoResumoDTO(Long id, String titulo, String slug, TipoEvento tipo, ModalidadeEvento modalidade,
        StatusEvento status, LocalDateTime dataInicio, LocalDateTime dataFim, String local, Long unidadeId,
        String unidadeNome, Long comissaoId, String comissaoNome, Integer capacidade, boolean gratuito,
        BigDecimal valorBase, boolean publico, String bannerUrl, int cargaHorariaTotal, PapelEvento papel,
        Long ocupadas, BigDecimal arrecadado) {

    /** Mesmo resumo com as vagas ocupadas e o valor ja recebido (null quando o papel nao ve financeiro). */
    public EventoResumoDTO comNumeros(Long ocupadas, BigDecimal arrecadado) {
        return new EventoResumoDTO(id, titulo, slug, tipo, modalidade, status, dataInicio, dataFim, local, unidadeId,
                unidadeNome, comissaoId, comissaoNome, capacidade, gratuito, valorBase, publico, bannerUrl,
                cargaHorariaTotal, papel, ocupadas, arrecadado);
    }
}
