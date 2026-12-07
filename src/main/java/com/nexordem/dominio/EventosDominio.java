package com.nexordem.dominio;

/**
 * Eventos de dominio do modulo de eventos, publicados com o ApplicationEventPublisher. Os e-mails automaticos
 * (fase 4) escutam estes eventos depois do commit.
 */
public final class EventosDominio {

    private EventosDominio() {
    }

    /** Inscricao passou a CONFIRMADA (direto, pagamento confirmado, comprovante aprovado ou promocao). */
    public record InscricaoConfirmada(Long inscricaoId) {
    }

    /** Inscricao feita (qualquer situacao inicial, inclusive lista de espera). */
    public record InscricaoRecebida(Long inscricaoId) {
    }

    /** Saiu da lista de espera porque abriu vaga. */
    public record InscricaoPromovida(Long inscricaoId) {
    }

    public record InscricaoCancelada(Long inscricaoId) {
    }

    /** Evento cancelado: as inscricoes ativas sao canceladas na mesma transacao. */
    public record EventoCancelado(Long eventoId, String motivo) {
    }

    /** Evento finalizado (pode disparar a emissao automatica de certificados). */
    public record EventoFinalizado(Long eventoId, Long usuarioId) {
    }

    /** Emissao de certificados em lote gravada: o processamento roda em segundo plano depois do commit. */
    public record EmissaoSolicitada(Long emissaoId) {
    }
}
