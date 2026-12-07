package com.nexordem.dto;

/** Pagina publica de descadastro: o endereco mascarado e se ja esta fora dos comunicados. */
public record DescadastroDTO(String email, boolean descadastrado) {
}
