package com.nexordem.dto;

import com.nexordem.enumerator.CategoriaCertificado;
import com.nexordem.mailing.enumerator.ModoEdicao;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * Criar ou salvar um template de certificado. Cada salvamento gera uma versao nova.
 *
 * @param unidadeId so na criacao (nula = do sistema, so o SUPER_ADMIN)
 */
public record CertificadoTemplateRequestDTO(@NotBlank @Size(max = 150) String nome, @Size(max = 300) String descricao,
        Long unidadeId, CategoriaCertificado categoria, ModoEdicao modoEdicao, @NotNull JsonNode design) {
}
