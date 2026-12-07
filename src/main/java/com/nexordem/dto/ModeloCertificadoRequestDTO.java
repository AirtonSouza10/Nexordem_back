package com.nexordem.dto;

import java.util.List;
import java.util.UUID;

import com.nexordem.certificado.CampoPosicionado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.enumerator.TipoModeloCertificado;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * HTML: htmlConteudo obrigatorio. IMAGEM_FUNDO: imagemFundoId e campos (o CSS e o verso continuam valendo para o
 * verso).
 */
public record ModeloCertificadoRequestDTO(Long unidadeId,
        @NotBlank(message = "Informe o nome") @Size(max = 150) String nome, TipoModeloCertificado tipo,
        @NotNull(message = "Informe a orientação") OrientacaoCertificado orientacao,
        @Size(max = 200_000) String htmlConteudo, @Size(max = 200_000) String cssConteudo,
        @Size(max = 200_000) String versoHtml, UUID imagemFundoId, @Size(max = 40) List<CampoPosicionado> campos,
        Boolean ativo) {
}
