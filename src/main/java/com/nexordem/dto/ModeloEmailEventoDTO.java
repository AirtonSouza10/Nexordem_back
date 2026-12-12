package com.nexordem.dto;

/** Um modelo que pode servir de base para o e-mail do evento (galeria do "Trocar modelo"). */
public record ModeloEmailEventoDTO(Long id, String nome, String descricao, String thumbnailUrl, boolean sistema,
        boolean padrao, String assunto) {
}
