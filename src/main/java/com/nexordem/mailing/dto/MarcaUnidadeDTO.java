package com.nexordem.mailing.dto;

/** Logotipo efetivo da unidade para o bloco "Logo" do editor (URL absoluta e publica, PNG). */
public record MarcaUnidadeDTO(Long unidadeId, String unidadeNome, String logoUrl, int largura, int altura,
        String alt) {
}
