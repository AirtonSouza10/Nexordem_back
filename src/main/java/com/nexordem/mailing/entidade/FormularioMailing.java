package com.nexordem.mailing.entidade;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Formulario publico de inscricao na lista da unidade (com dupla confirmacao por e-mail). */
@Entity
@Table(name = "mailing_formulario")
@Getter
@Setter
@NoArgsConstructor
public class FormularioMailing {

    @Id
    @Column(name = "unidade_id")
    private Long unidadeId;

    @Column(nullable = false)
    private boolean ativo;

    @Column(nullable = false, length = 150)
    private String titulo;

    @Column(length = 600)
    private String texto;

    /** Categoria de quem se inscreve (ou a sugerida, quando a pessoa pode escolher). */
    @Column(name = "categoria_padrao_id")
    private Long categoriaPadraoId;

    /** A pessoa escolhe a categoria entre as ativas da unidade. */
    @Column(name = "permitir_escolher", nullable = false)
    private boolean permitirEscolher;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @PrePersist
    void aoCriar() {
        criadoEm = LocalDateTime.now();
        atualizadoEm = criadoEm;
    }

    @PreUpdate
    void aoAlterar() {
        atualizadoEm = LocalDateTime.now();
    }
}
