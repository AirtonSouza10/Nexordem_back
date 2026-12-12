package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.CategoriaCertificado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.mailing.enumerator.ModoEdicao;

import tools.jackson.databind.JsonNode;

/** Template de certificado do editor visual (design so na consulta de um template). */
public record CertificadoTemplateDTO(Long id, String nome, String descricao, Long unidadeId, String unidadeNome,
        Long eventoId, CategoriaCertificado categoria, OrientacaoCertificado orientacao, ModoEdicao modoEdicao,
        boolean fabrica, boolean ativo, int versaoAtual, LocalDateTime atualizadoEm, boolean podeEditar,
        JsonNode design) {
}
