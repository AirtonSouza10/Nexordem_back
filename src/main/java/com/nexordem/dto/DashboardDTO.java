package com.nexordem.dto;

import java.util.List;

import com.nexordem.enumerator.StatusDiretoria;

/** Resumo de uma unidade: totais, uma linha por comissao ativa e pessoas (unicas) por tipo. */
public record DashboardDTO(Long unidadeId, String unidadeNome, Totais totais, List<LinhaComissao> comissoes,
        List<PessoasPorTipo> pessoasPorTipo) {

    public record Totais(long comissoes, long diretoriaOk, long faltaIntegrantes, long semContato,
            long cargosPreenchidos, long cargosVagos, long advogados, long membrosSemCargo, long estudantesEOuvintes,
            long totalIntegrantes, long pendentes, long pessoasUnicas) {
    }

    public record LinhaComissao(Long id, String nome, StatusDiretoria statusDiretoria, ContagemComissaoDTO contagem) {
    }

    public record PessoasPorTipo(String tipo, String tipoNome, long quantidade) {
    }
}
