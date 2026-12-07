package com.nexordem.entidade;

import com.nexordem.enumerator.StatusDiretoria;
import com.nexordem.utils.TextoUtils;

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
@Table(name = "comissao")
@Getter
@Setter
@NoArgsConstructor
public class Comissao extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_id", nullable = false)
    private Unidade unidade;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(name = "nome_normalizado", nullable = false, length = 200)
    private String nomeNormalizado;

    @Column(columnDefinition = "text")
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_diretoria", nullable = false, length = 30)
    private StatusDiretoria statusDiretoria = StatusDiretoria.FALTA_INTEGRANTES;

    /** Quando true, o status foi definido manualmente (ex.: SEM_CONTATO) e nao e recalculado. */
    @Column(name = "status_diretoria_manual", nullable = false)
    private boolean statusDiretoriaManual = false;

    @Column(nullable = false)
    private boolean ativo = true;

    @Override
    @PrePersist
    protected void aoCriar() {
        super.aoCriar();
        nomeNormalizado = TextoUtils.normalizar(nome);
    }

    @Override
    @PreUpdate
    protected void aoAtualizar() {
        super.aoAtualizar();
        nomeNormalizado = TextoUtils.normalizar(nome);
    }
}
