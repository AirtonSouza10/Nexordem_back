package com.nexordem.dto;

/**
 * Fonte disponivel no editor de certificados.
 *
 * @param id nulo nas fontes embutidas do sistema
 * @param arquivo referencia para o render ("fonte:ID"); nulo nas embutidas
 */
public record FonteCertificadoDTO(Long id, String familia, int peso, String estilo, boolean sistema,
        String arquivo) {
}
