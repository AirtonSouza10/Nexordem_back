package com.nexordem.mailing.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Relatorio de uma campanha. Taxas em percentual sobre os enviados (0 quando nada foi enviado);
 * {@code taxaCliquesPorAbertura} e a de cliques sobre quem abriu. A linha do tempo vem por hora nas primeiras
 * 72 horas e por dia depois disso ({@code granularidade} HORA ou DIA).
 */
public record RelatorioCampanhaDTO(Long campanhaId, boolean rastrearAberturas, boolean rastrearCliques,
        long destinatarios, long enviados, long falhas, long ignorados, long aberturasUnicas, long aberturasTotais,
        long cliquesUnicos, long cliquesTotais, long descadastros, long bounces, double taxaAbertura,
        double taxaCliques, double taxaCliquesPorAbertura, double taxaDescadastro, String granularidade,
        List<Ponto> linhaDoTempo, List<Link> links) {

    public record Ponto(LocalDateTime inicio, long aberturas, long cliques) {
    }

    /** {@code pessoas}: destinatarios diferentes que clicaram no link. */
    public record Link(Long id, String url, long cliques, long pessoas) {
    }
}
