package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nexordem.enumerator.ModalidadeEvento;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.TipoEvento;

public record EventoPublicoResumoDTO(String slug, String titulo, TipoEvento tipo, ModalidadeEvento modalidade,
        StatusEvento status, LocalDateTime dataInicio, LocalDateTime dataFim, String local, String unidadeNome,
        String comissaoNome, boolean gratuito, BigDecimal valorAtual, String bannerUrl, boolean inscricoesAbertas) {
}
