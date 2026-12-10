package com.nexordem.mailing.dto;

import java.time.LocalDateTime;

/** podeEditar: o usuario logado pode alterar/excluir (a pessoal e dele; a da unidade exige gestor). */
public record AssinaturaDTO(Long id, Long unidadeId, String nome, boolean daUnidade, boolean padrao,
        AssinaturaConteudoDTO conteudo, String html, boolean podeEditar, LocalDateTime criadoEm,
        LocalDateTime atualizadoEm) {
}
