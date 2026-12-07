package com.nexordem.entidade;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nexordem.enumerator.ModalidadeEvento;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.TipoEvento;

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

@Entity
@Table(name = "evento")
@Getter
@Setter
@NoArgsConstructor
public class Evento extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_id", nullable = false)
    private Unidade unidade;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comissao_id")
    private Comissao comissao;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(nullable = false, length = 120, unique = true)
    private String slug;

    /** HTML ja sanitizado. */
    @Column(columnDefinition = "text")
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoEvento tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ModalidadeEvento modalidade;

    @Column(length = 200)
    private String local;

    @Column(length = 300)
    private String endereco;

    @Column(name = "link_transmissao", length = 500)
    private String linkTransmissao;

    @Column(name = "data_inicio", nullable = false)
    private LocalDateTime dataInicio;

    @Column(name = "data_fim", nullable = false)
    private LocalDateTime dataFim;

    /** Em minutos. Soma das sessoes, salvo quando informada manualmente. */
    @Column(name = "carga_horaria_total", nullable = false)
    private int cargaHorariaTotal;

    @Column(name = "carga_horaria_manual", nullable = false)
    private boolean cargaHorariaManual;

    /** Nulo = ilimitado. */
    private Integer capacidade;

    @Column(name = "permite_lista_espera", nullable = false)
    private boolean permiteListaEspera;

    @Column(name = "inscricoes_abertura")
    private LocalDateTime inscricoesAbertura;

    @Column(name = "inscricoes_encerramento")
    private LocalDateTime inscricoesEncerramento;

    @Column(nullable = false)
    private boolean gratuito = true;

    @Column(name = "valor_base", precision = 12, scale = 2)
    private BigDecimal valorBase;

    @Column(name = "instrucoes_pagamento", columnDefinition = "text")
    private String instrucoesPagamento;

    @Column(name = "horas_limite_cancelamento", nullable = false)
    private int horasLimiteCancelamento = 24;

    @Column(name = "frequencia_minima_certificado", nullable = false)
    private int frequenciaMinimaCertificado = 75;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatusEvento status = StatusEvento.RASCUNHO;

    @Column(name = "motivo_cancelamento", length = 500)
    private String motivoCancelamento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "banner_arquivo_id")
    private Arquivo banner;

    /** Aparece na listagem publica de eventos. */
    @Column(nullable = false)
    private boolean publico = true;

    @Column(name = "criado_por")
    private Long criadoPor;
}
