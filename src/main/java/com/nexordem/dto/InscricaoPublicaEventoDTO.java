package com.nexordem.dto;

import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Inscricao pelo formulario publico. {@code site} e a armadilha para robos (deve chegar vazio);
 * {@code captcha} e o token do Cloudflare Turnstile, exigido so quando a chave esta configurada.
 */
public record InscricaoPublicaEventoDTO(
        @NotNull(message = "Informe seus dados") @Valid DadosParticipanteDTO participante,
        @NotNull(message = "Escolha a categoria") Long categoriaId,
        @Size(max = 30) String cupom,
        Map<Long, Object> respostas,
        Boolean aceiteLgpd,
        String site,
        @Size(max = 4000) String captcha) {
}
