package com.nexordem.mailing.dto;

import java.util.List;

/** Formulario publico como o visitante ve: categorias so quando ele pode escolher. */
public record FormularioPublicoDTO(Long unidadeId, String unidadeNome, String titulo, String texto,
        Long categoriaPadraoId, List<Categoria> categorias, String captchaChaveSite) {

    public record Categoria(Long id, String nome, String descricao) {
    }
}
