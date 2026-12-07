package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.enumerator.TipoModeloCertificado;

public record ModeloCertificadoDTO(Long id, Long unidadeId, String unidadeNome, String nome, TipoModeloCertificado tipo,
        OrientacaoCertificado orientacao, String htmlConteudo, String cssConteudo, String versoHtml, boolean ativo,
        boolean padrao, LocalDateTime atualizadoEm) {
}
