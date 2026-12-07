package com.nexordem.entidade;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Preco por periodo ("1o lote"). Sem lotes, vale o valor base do evento. */
@Entity
@Table(name = "lote_ingresso")
@Getter
@Setter
@NoArgsConstructor
public class LoteIngresso extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evento_id", nullable = false)
    private Evento evento;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal valor;

    @Column(name = "inicio_vigencia")
    private LocalDateTime inicioVigencia;

    @Column(name = "fim_vigencia")
    private LocalDateTime fimVigencia;

    @Column(name = "quantidade_maxima")
    private Integer quantidadeMaxima;

    @Column(nullable = false)
    private int ordem;
}
