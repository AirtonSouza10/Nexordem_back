package com.nexordem.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.nexordem.certificado.CampoPosicionado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.enumerator.TipoModeloCertificado;

/** imagemFundoId e campos: so no modelo com imagem de fundo. */
public record ModeloCertificadoDTO(Long id, Long unidadeId, String unidadeNome, String nome, TipoModeloCertificado tipo,
        OrientacaoCertificado orientacao, String htmlConteudo, String cssConteudo, String versoHtml, UUID imagemFundoId,
        String imagemFundoTipo, List<CampoPosicionado> campos, boolean ativo, boolean padrao,
        LocalDateTime atualizadoEm) {
}
