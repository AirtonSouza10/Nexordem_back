package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.mailing.enumerator.CategoriaTemplate;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.enumerator.ModoEdicao;

/** Item da galeria (sem o conteudo). thumbnailUrl absoluta; podeEditar: o usuario logado pode alterar. */
public record TemplateResumoDTO(Long id, Long unidadeId, String nome, String descricao, CategoriaTemplate categoria,
        ModoEdicao modoEdicao, boolean sistema, boolean ativo, int versao, String thumbnailUrl, boolean podeEditar,
        LocalDateTime atualizadoEm, EscopoTemplate escopo, FinalidadeEmailEvento finalidade, Long eventoId,
        boolean padrao) {
}
