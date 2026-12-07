package com.nexordem.dto;

import java.util.List;

import jakarta.validation.constraints.Size;

/** Emissao em lote: os escolhidos ou todos os elegiveis ainda sem certificado valido. */
public record EmitirCertificadosDTO(@Size(max = 5000) List<Long> inscricaoIds, @Size(max = 1000) List<Long> equipeIds,
        boolean todosElegiveis, boolean enviarEmail) {
}
