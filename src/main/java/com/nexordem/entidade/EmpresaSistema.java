package com.nexordem.entidade;

import java.time.LocalDate;

import com.nexordem.enumerator.SituacaoLiberacao;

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

/** Liberacao de um sistema para uma empresa, com vigencia. So o administrador master altera. */
@Entity
@Table(name = "empresa_sistema")
@Getter
@Setter
@NoArgsConstructor
public class EmpresaSistema extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sistema_id", nullable = false)
    private Sistema sistema;

    @Column(nullable = false)
    private LocalDate inicio;

    /** Ultimo dia da liberacao (inclusive); nulo = sem prazo. */
    private LocalDate fim;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SituacaoLiberacao situacao = SituacaoLiberacao.ATIVA;

    /** Ativa e dentro da vigencia na data informada. */
    public boolean isVigente(LocalDate data) {
        return situacao == SituacaoLiberacao.ATIVA && !data.isBefore(inicio) && (fim == null || !data.isAfter(fim));
    }
}
