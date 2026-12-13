package com.nexordem.entidade;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Comissao em que o inscrito toma posse no evento (termo de posse). Uma inscricao pode ter varias: sai um termo por
 * comissao. Preenchida pela inscricao em lote da comissao ou na ficha da inscricao.
 */
@Entity
@Table(name = "inscricao_comissao_posse")
@Getter
@Setter
@NoArgsConstructor
public class InscricaoComissaoPosse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inscricao_id", nullable = false)
    private InscricaoEvento inscricao;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comissao_id", nullable = false)
    private Comissao comissao;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "criado_por")
    private Long criadoPor;

    public InscricaoComissaoPosse(InscricaoEvento inscricao, Comissao comissao, Long criadoPor) {
        this.inscricao = inscricao;
        this.comissao = comissao;
        this.criadoPor = criadoPor;
    }

    @PrePersist
    void aoCriar() {
        criadoEm = LocalDateTime.now();
    }
}
