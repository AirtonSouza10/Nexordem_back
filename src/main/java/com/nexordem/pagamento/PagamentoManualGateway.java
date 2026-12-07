package com.nexordem.pagamento;

import java.util.Map;

import org.springframework.stereotype.Component;

import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.enumerator.StatusPagamento;

/** Pagamento sem integracao: mostra as instrucoes do evento (chave PIX etc.) e espera a confirmacao manual. */
@Component
public class PagamentoManualGateway implements GatewayPagamento {

    @Override
    public String nome() {
        return null;
    }

    @Override
    public Cobranca criarCobranca(InscricaoEvento inscricao) {
        return new Cobranca(null, inscricao.getEvento().getInstrucoesPagamento(), null, null);
    }

    @Override
    public StatusPagamento consultarStatus(String referencia) {
        return StatusPagamento.PENDENTE;
    }

    @Override
    public Notificacao processarWebhook(String corpo, Map<String, String> cabecalhos) {
        return null;
    }
}
