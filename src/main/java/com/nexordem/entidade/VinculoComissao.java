package com.nexordem.entidade;

import java.time.LocalDateTime;

import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.OrigemVinculo;
import com.nexordem.enumerator.StatusContato;
import com.nexordem.enumerator.StatusVinculo;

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
@Table(name = "vinculo_comissao")
@Getter
@Setter
@NoArgsConstructor
public class VinculoComissao extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pessoa_id", nullable = false)
    private Pessoa pessoa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comissao_id", nullable = false)
    private Comissao comissao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Cargo cargo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusVinculo status = StatusVinculo.PENDENTE;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_contato", nullable = false, length = 30)
    private StatusContato statusContato = StatusContato.SEM_MARCACAO;

    @Column(name = "data_inscricao", nullable = false)
    private LocalDateTime dataInscricao = LocalDateTime.now();

    @Column(name = "data_aprovacao")
    private LocalDateTime dataAprovacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "aprovado_por")
    private Usuario aprovadoPor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrigemVinculo origem;

    @Column(columnDefinition = "text")
    private String observacoes;
}
