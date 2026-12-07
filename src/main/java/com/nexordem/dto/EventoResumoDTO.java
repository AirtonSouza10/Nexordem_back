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
        BigDecimal valorBase, boolean publico, String bannerUrl, int cargaHorariaTotal, PapelEvento papel) {
}
