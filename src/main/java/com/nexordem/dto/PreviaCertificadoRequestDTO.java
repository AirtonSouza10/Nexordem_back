package com.nexordem.dto;

import java.util.List;
import java.util.UUID;

import com.nexordem.certificado.CampoPosicionado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.enumerator.TipoModeloCertificado;

import jakarta.validation.constraints.Size;

/**
 * Pre-visualizacao de um modelo (ainda nao salvo) com dados de exemplo.
 * unidadeId: de quem sao os logotipos usados na previa (nulo = os gerais do cliente).
 */
public record PreviaCertificadoRequestDTO(TipoModeloCertificado tipo, OrientacaoCertificado orientacao,
        @Size(max = 200_000) String htmlConteudo, @Size(max = 200_000) String cssConteudo,
        @Size(max = 200_000) String versoHtml, UUID imagemFundoId, @Size(max = 40) List<CampoPosicionado> campos,
        Boolean verso, Long unidadeId) {
}
