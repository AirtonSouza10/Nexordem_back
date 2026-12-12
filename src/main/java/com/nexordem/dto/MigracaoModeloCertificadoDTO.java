package com.nexordem.dto;

import java.util.List;

import com.nexordem.enumerator.TipoModeloCertificado;

/**
 * Situacao de um modelo antigo na conversao para o editor visual.
 *
 * @param situacao CONVERTIDO (ha template), HTML (segue como modelo avancado) ou PENDENTE (nao foi possivel converter)
 * @param similaridade 0..1 entre o PDF antigo e o novo com os dados de exemplo (nula se nao deu para comparar)
 */
public record MigracaoModeloCertificadoDTO(Long modeloId, String nome, TipoModeloCertificado tipo, String unidadeNome,
        boolean ativo, String situacao, Long templateId, Double similaridade, List<String> avisos) {
}
