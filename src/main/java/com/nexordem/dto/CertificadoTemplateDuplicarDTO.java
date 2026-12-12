package com.nexordem.dto;

import jakarta.validation.constraints.Size;

/**
 * Copia de um template de certificado.
 *
 * @param nome nome da copia (vazio: nome original + "(copia)")
 * @param unidadeId unidade da copia (nula: do sistema, so administrador)
 */
public record CertificadoTemplateDuplicarDTO(@Size(max = 150) String nome, Long unidadeId) {
}
