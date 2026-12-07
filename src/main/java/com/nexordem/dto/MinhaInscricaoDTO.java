package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.StatusComprovante;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.enumerator.StatusPagamento;

/** O que o proprio participante ve da inscricao (consulta por codigo + CPF e tela de confirmacao). */
public record MinhaInscricaoDTO(String codigo, String nome, String cpfMascarado, String categoriaNome,
        StatusInscricao status, String eventoTitulo, String eventoSlug, LocalDateTime eventoInicio,
        LocalDateTime eventoFim, String eventoLocal, BigDecimal valorBase, BigDecimal valorDesconto,
        BigDecimal valorFinal, boolean isento, List<ResultadoPrecoDTO.Desconto> descontos,
        String instrucoesPagamento, boolean exigeComprovante, StatusComprovante comprovanteStatus,
        String comprovanteObservacao, List<PagamentoParticipante> pagamentos, boolean podeCancelar,
        LocalDateTime cancelavelAte, boolean podeEnviarPagamento, Integer posicaoListaEspera) {

    public record PagamentoParticipante(BigDecimal valor, StatusPagamento status, LocalDateTime criadoEm) {
    }
}
