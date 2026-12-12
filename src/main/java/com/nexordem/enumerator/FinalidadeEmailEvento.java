package com.nexordem.enumerator;

/**
 * E-mails dos eventos que usam template. automatico: o sistema envia sozinho (os outros sao usados no envio manual).
 * legado: a finalidade equivalente dos modelos antigos (ModeloEmail), usada enquanto nao houver template.
 */
public enum FinalidadeEmailEvento {
    INSCRICAO_RECEBIDA("Inscrição recebida", "Quando a inscrição precisa da conferência de um comprovante.", true,
            FinalidadeEmail.INSCRICAO_RECEBIDA),
    PENDENTE_PAGAMENTO("Pagamento pendente", "Quando a inscrição é feita e falta pagar.", true,
            FinalidadeEmail.INSCRICAO_RECEBIDA),
    CONFIRMACAO_INSCRICAO("Inscrição confirmada", "Inscrição gratuita, isenta ou aprovada, com o QR code.", true,
            FinalidadeEmail.CONFIRMACAO_INSCRICAO),
    PAGAMENTO_CONFIRMADO("Pagamento confirmado", "Quando o pagamento é confirmado, com o QR code.", true,
            FinalidadeEmail.PAGAMENTO_CONFIRMADO),
    LEMBRETE("Lembrete", "Alguns dias antes do evento, para os confirmados.", true, FinalidadeEmail.LEMBRETE),
    LISTA_ESPERA("Lista de espera", "Quando a pessoa entra na lista de espera.", true,
            FinalidadeEmail.INSCRICAO_RECEBIDA),
    VAGA_LIBERADA("Vaga liberada", "Quando alguém da lista de espera ganha a vaga.", true,
            FinalidadeEmail.VAGA_LIBERADA),
    CANCELAMENTO_INSCRICAO("Inscrição cancelada", "Quando a inscrição é cancelada ou recusada.", true,
            FinalidadeEmail.CANCELAMENTO),
    CANCELAMENTO_EVENTO("Evento cancelado", "Para os inscritos, quando o evento é cancelado.", true,
            FinalidadeEmail.CANCELAMENTO),
    CERTIFICADO_DISPONIVEL("Certificado disponível", "Envio do certificado, com o PDF em anexo.", true,
            FinalidadeEmail.CERTIFICADO),
    COMUNICADO_PARTICIPANTES("Comunicado aos participantes", "Base dos comunicados enviados pela equipe.", false,
            FinalidadeEmail.COMUNICADO),
    CONVITE_PALESTRANTE("Convite para palestrante", "Base do convite enviado à equipe do evento.", false,
            FinalidadeEmail.COMUNICADO);

    private final String rotulo;
    private final String descricao;
    private final boolean automatico;
    private final FinalidadeEmail legado;

    FinalidadeEmailEvento(String rotulo, String descricao, boolean automatico, FinalidadeEmail legado) {
        this.rotulo = rotulo;
        this.descricao = descricao;
        this.automatico = automatico;
        this.legado = legado;
    }

    public String rotulo() {
        return rotulo;
    }

    public String descricao() {
        return descricao;
    }

    public boolean automatico() {
        return automatico;
    }

    public FinalidadeEmail legado() {
        return legado;
    }
}
