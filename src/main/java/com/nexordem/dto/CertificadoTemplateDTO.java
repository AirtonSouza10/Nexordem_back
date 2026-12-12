package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.CategoriaCertificado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.mailing.enumerator.ModoEdicao;

import tools.jackson.databind.JsonNode;

/**
 * Template de certificado do editor visual (design so na consulta de um template).
 *
 * @param layoutTravado copia de evento de um modelo "so conteudo": so os textos editaveis mudam
 * @param modeloLegadoId modelo antigo (imagem de fundo) do qual este foi convertido
 */
public record CertificadoTemplateDTO(Long id, String nome, String descricao, Long unidadeId, String unidadeNome,
        Long eventoId, CategoriaCertificado categoria, OrientacaoCertificado orientacao, ModoEdicao modoEdicao,
        boolean fabrica, boolean ativo, int versaoAtual, LocalDateTime atualizadoEm, boolean podeEditar,
        boolean layoutTravado, Long origemId, Long modeloLegadoId, JsonNode design) {
}
