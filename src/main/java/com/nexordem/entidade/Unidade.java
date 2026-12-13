package com.nexordem.entidade;

import com.nexordem.enumerator.TipoUnidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "unidade")
@Getter
@Setter
@NoArgsConstructor
public class Unidade extends EntidadeBase {

    @Column(nullable = false, length = 150)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoUnidade tipo;

    @Column(length = 100)
    private String cidade;

    @Column(nullable = false, length = 2, columnDefinition = "bpchar(2)")
    private String uf = "DF";

    /** Empresa dona da unidade. Uma subsecao e sempre da mesma empresa da sua sede. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidade_pai_id")
    private Unidade unidadePai;

    @Column(nullable = false)
    private boolean ativo = true;

    /** Subsecao sem empresa informada herda a da sede. */
    @PrePersist
    @PreUpdate
    void herdarEmpresaDaSede() {
        if (empresa == null && unidadePai != null) {
            empresa = unidadePai.getEmpresa();
        }
    }
}
