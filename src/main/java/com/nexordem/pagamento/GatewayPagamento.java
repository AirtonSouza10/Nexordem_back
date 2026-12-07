package com.nexordem.pagamento;

import java.util.Map;

import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.enumerator.StatusPagamento;

/**
 * Ponto de extensao para um meio de pagamento. Hoje so existe {@link PagamentoManualGateway}: a equipe do evento
 * confere o PIX/transferencia e confirma o pagamento na tela. Um gateway real (PIX dinamico, cartao) implementa esta
 * interface, grava gateway/gatewayReferencia no Pagamento e confirma pelo webhook.
 */
public interface GatewayPagamento {

    /** Nome gravado em Pagamento.gateway (nulo no manual). */
    String nome();

    /** Gera a cobranca da inscricao e devolve o que mostrar ao participante. */
    Cobranca criarCobranca(InscricaoEvento inscricao);

    /** Situacao atual de uma cobranca no gateway. */
    StatusPagamento consultarStatus(String referencia);

    /** Trata a notificacao do gateway; devolve a referencia e a nova situacao, ou nulo se nao for de pagamento. */
    Notificacao processarWebhook(String corpo, Map<String, String> cabecalhos);

    record Cobranca(String referencia, String instrucoes, String copiaECola, String urlPagamento) {
    }

    record Notificacao(String referencia, StatusPagamento status) {
    }
}
