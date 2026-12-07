package com.nexordem.entidade;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nexordem.enumerator.FormaPagamento;
import com.nexordem.enumerator.StatusPagamento;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Pagamento de uma inscricao. Sem gateway por enquanto: registrado e confirmado manualmente. */
@Entity
@Table(name = "pagamento")
@Getter
@Setter
@NoArgsConstructor
public class Pagamento extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inscricao_id", nullable = false)
    private InscricaoEvento inscricao;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal valor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FormaPagamento forma;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusPagamento status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comprovante_arquivo_id")
    private Arquivo comprovante;

    @Column(name = "enviado_pelo_participante", nullable = false)
    private boolean enviadoPeloParticipante;

    @Column(name = "confirmado_por")
    private Long confirmadoPor;

    @Column(name = "confirmado_em")
    private LocalDateTime confirmadoEm;

    @Column(length = 500)
    private String observacao;

    /** Reservado para a integracao futura com um gateway (nulo no pagamento manual). */
    @Column(length = 30)
    private String gateway;

    @Column(name = "gateway_referencia", length = 100)
    private String gatewayReferencia;
}
