package com.nexordem.entidade;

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

/** Item da programacao do evento (aula, dia, painel). */
@Entity
@Table(name = "sessao_evento")
@Getter
@Setter
@NoArgsConstructor
public class SessaoEvento extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evento_id", nullable = false)
    private Evento evento;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(columnDefinition = "text")
    private String descricao;

    @Column(nullable = false)
    private LocalDateTime inicio;

    @Column(nullable = false)
    private LocalDateTime fim;

    @Column(length = 200)
    private String local;

    /** Em minutos. */
    @Column(name = "carga_horaria", nullable = false)
    private int cargaHoraria;

    @Column(nullable = false)
    private int ordem;
}
