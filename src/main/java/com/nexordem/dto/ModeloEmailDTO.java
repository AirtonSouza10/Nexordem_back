package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.FinalidadeEmail;

public record ModeloEmailDTO(Long id, Long unidadeId, String unidadeNome, String nome, FinalidadeEmail finalidade,
        String assunto, String corpoHtml, boolean ativo, boolean padrao, boolean visual,
        LocalDateTime atualizadoEm, LocalDateTime migradoEm, Long templateId) {
}
