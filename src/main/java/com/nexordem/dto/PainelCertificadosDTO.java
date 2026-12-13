package com.nexordem.dto;

import java.util.List;

public record PainelCertificadosDTO(List<ElegivelCertificadoDTO> participantes, List<ElegivelCertificadoDTO> equipe,
        int frequenciaMinima, boolean podeEmitir, String motivoNaoEmite, long validos, long revogados,
        EmissaoCertificadosDTO emissao, boolean termoPosse) {
}
