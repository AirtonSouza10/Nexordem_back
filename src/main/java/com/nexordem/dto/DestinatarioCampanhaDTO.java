package com.nexordem.dto;

/**
 * Uma pessoa encontrada pelo filtro. {@code motivo} nulo: vai receber; senao, por que fica de fora (sem e-mail,
 * descadastrada, sem certificado).
 */
public record DestinatarioCampanhaDTO(Long inscricaoId, Long equipeId, Long pessoaId, String nome, String email,
        String origem, String motivo) {
}
