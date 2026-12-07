package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Painel e relatorios de um evento. Valores em reais; "previsto" soma o valor final das inscricoes que ocupam
 * vaga, "confirmado" soma os pagamentos confirmados.
 */
public record RelatorioEventoDTO(Indicadores indicadores, Financeiro financeiro, Map<String, Long> porStatus,
        List<PorCategoria> porCategoria, List<DescontoConcedido> descontos, List<PresencaSessao> presencaPorSessao,
        List<CertificadosPorTipo> certificados, List<InscricoesNoDia> inscricoesPorDia, LocalDateTime geradoEm) {

    public record Indicadores(long inscritos, long confirmados, long pendentesPagamento, long pendentesAprovacao,
            long listaEspera, long cancelados, Integer capacidade, Long vagasRestantes, long presentes,
            int frequenciaMinima, long elegiveisCertificado, long certificadosValidos, long certificadosRevogados,
            long emailsEnviados, long emailsComFalha) {
    }

    public record Financeiro(boolean gratuito, BigDecimal previsto, BigDecimal confirmado, BigDecimal aReceber,
            BigDecimal descontos, long isentos) {
    }

    public record PorCategoria(String categoria, long inscritos, long confirmados, BigDecimal previsto,
            BigDecimal confirmado, BigDecimal descontos) {
    }

    public record DescontoConcedido(String regra, String tipo, long usos, BigDecimal total) {
    }

    /** Sessao nula: evento sem programacao (presenca no evento todo). */
    public record PresencaSessao(Long sessaoId, String titulo, LocalDateTime inicio, long presentes,
            long confirmados, int percentual) {
    }

    public record CertificadosPorTipo(String tipo, long validos, long revogados, long enviadosPorEmail) {
    }

    public record InscricoesNoDia(LocalDate dia, long quantidade) {
    }
}
