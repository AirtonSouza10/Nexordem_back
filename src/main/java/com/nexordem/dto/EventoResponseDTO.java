package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nexordem.enumerator.ModalidadeEvento;
import com.nexordem.enumerator.PapelEvento;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.TipoEvento;

public record EventoResponseDTO(Long id, Long unidadeId, String unidadeNome, Long comissaoId, String comissaoNome,
        String titulo, String slug, String descricao, TipoEvento tipo, ModalidadeEvento modalidade, String local,
        String endereco, String linkTransmissao, LocalDateTime dataInicio, LocalDateTime dataFim,
        int cargaHorariaTotal, boolean cargaHorariaManual, Integer capacidade, boolean permiteListaEspera,
        LocalDateTime inscricoesAbertura, LocalDateTime inscricoesEncerramento, boolean gratuito,
        BigDecimal valorBase, String instrucoesPagamento, int horasLimiteCancelamento,
        int frequenciaMinimaCertificado, StatusEvento status, String motivoCancelamento, String bannerUrl,
        boolean publico, long totalSessoes, long totalEquipe, LocalDateTime criadoEm, LocalDateTime atualizadoEm,
        PapelEvento papel) {
}
