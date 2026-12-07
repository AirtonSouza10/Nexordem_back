package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.CriterioDesconto;
import com.nexordem.enumerator.TipoDesconto;

public record RegraDescontoDTO(Long id, Long eventoId, Long unidadeId, String unidadeNome, String nome,
        TipoDesconto tipo, BigDecimal valor, CriterioDesconto criterio, Long categoriaId, String categoriaNome,
        String codigoCupom, Long comissaoId, String comissaoNome, Integer limiteUsos, int usosRealizados,
        LocalDateTime inicioVigencia, LocalDateTime fimVigencia, boolean exigeComprovante, boolean cumulativa,
        int prioridade, boolean ativo, List<String> cpfs) {
}
