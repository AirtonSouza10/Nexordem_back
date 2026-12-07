package com.nexordem.entidade;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.enumerator.TipoPergunta;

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

/** Pergunta extra do formulario de inscricao de um evento. */
@Entity
@Table(name = "pergunta_formulario")
@Getter
@Setter
@NoArgsConstructor
public class PerguntaFormulario extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evento_id", nullable = false)
    private Evento evento;

    @Column(nullable = false, length = 200)
    private String rotulo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoPergunta tipo;

    /** JSON com a lista de opcoes (SELECAO e MULTIPLA). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String opcoes;

    @Column(nullable = false)
    private boolean obrigatoria;

    @Column(nullable = false)
    private int ordem;
}
