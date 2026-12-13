package com.nexordem.dto;

import java.util.List;

import jakarta.validation.constraints.Size;

/** Emissao em lote: os escolhidos ou todos os elegiveis ainda sem certificado valido. */
public record EmitirCertificadosDTO(@Size(max = 5000) List<Long> inscricaoIds, @Size(max = 1000) List<Long> equipeIds,
        boolean todosElegiveis, boolean enviarEmail, @Size(max = 5000) List<Termo> termos) {

    public EmitirCertificadosDTO(List<Long> inscricaoIds, List<Long> equipeIds, boolean todosElegiveis,
            boolean enviarEmail) {
        this(inscricaoIds, equipeIds, todosElegiveis, enviarEmail, null);
    }

    /** Termo de posse escolhido: a inscricao e a comissao (um termo por comissao). */
    public record Termo(Long inscricaoId, Long comissaoId) {
    }
}
