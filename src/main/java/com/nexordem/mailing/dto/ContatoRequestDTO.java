package com.nexordem.mailing.dto;

import java.util.Map;

import com.nexordem.mailing.enumerator.BaseLegalLgpd;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** {@code consentimentoRegistrado}: marca a data do consentimento (obrigatorio na base CONSENTIMENTO ao criar). */
public record ContatoRequestDTO(
        @NotNull Long unidadeId,
        @NotNull(message = "Escolha a categoria do contato") Long categoriaId,
        @NotBlank @Size(max = 200) String nome,
        @NotBlank @Size(max = 150) String email,
        @Size(max = 30) String telefone,
        @Size(max = 200) String organizacao,
        @Size(max = 120) String cargo,
        @Size(max = 120) String cidade,
        @Size(max = 2) String uf,
        Long pessoaId,
        Map<String, String> camposExtras,
        @NotNull(message = "Informe a base legal (LGPD)") BaseLegalLgpd baseLegalLgpd,
        Boolean consentimentoRegistrado) {

    public boolean consentimento() {
        return Boolean.TRUE.equals(consentimentoRegistrado);
    }
}
