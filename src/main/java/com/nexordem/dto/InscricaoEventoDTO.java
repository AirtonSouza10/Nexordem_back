package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.OrigemInscricao;
import com.nexordem.enumerator.StatusComprovante;
import com.nexordem.enumerator.StatusInscricao;

/** Detalhe da inscricao para a equipe do evento. */
public record InscricaoEventoDTO(Long id, Long eventoId, String codigo, Long pessoaId, String nome, String cpf,
        String oab, String email, String telefone, Long categoriaId, String categoriaNome, String loteNome,
        StatusInscricao status, OrigemInscricao origem, BigDecimal valorBase, BigDecimal valorDesconto,
        BigDecimal valorFinal, boolean isento, List<ResultadoPrecoDTO.Desconto> descontos, String cupomInformado,
        boolean exigeComprovante, boolean temComprovante, StatusComprovante comprovanteStatus,
        String comprovanteObservacao, List<Resposta> respostas, boolean aceiteLgpd, LocalDateTime dataAceite,
        LocalDateTime dataInscricao, LocalDateTime confirmadaEm, LocalDateTime canceladaEm,
        String motivoCancelamento, List<PagamentoDTO> pagamentos) {

    public record Resposta(Long perguntaId, String pergunta, String resposta) {
    }
}
