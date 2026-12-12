package com.nexordem.dto;

import java.util.List;

import jakarta.validation.constraints.Size;

/**
 * Previa ou teste de um e-mail do evento. Sem html: usa o template escolhido para o evento; com html: o conteudo
 * ainda em edicao. Sem codigo de inscricao: participante de exemplo com os dados reais do evento.
 * @param emails so no envio de teste (ate 5)
 */
public record PreviaEmailEventoRequestDTO(String codigoInscricao, @Size(max = 250) String assunto,
        @Size(max = 250) String preHeader, String html, @Size(max = 5) List<String> emails) {
}
