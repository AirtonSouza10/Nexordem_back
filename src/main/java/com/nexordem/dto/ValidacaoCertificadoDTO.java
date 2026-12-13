package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.StatusCertificado;

/** O que a pagina publica de validacao mostra. Sem CPF. */
public record ValidacaoCertificadoDTO(String codigo, StatusCertificado status, String nome, String tipo,
        String funcao, String eventoTitulo, String eventoPeriodo, String unidade, String cargaHoraria,
        LocalDateTime emitidoEm, String motivoRevogacao, LocalDateTime revogadoEm, String hashArquivo, Long unidadeId,
        String documento, String comissao) {
}
