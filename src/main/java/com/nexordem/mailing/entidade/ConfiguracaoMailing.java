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

/** Limites de envio das campanhas de uma unidade. */
@Entity
@Table(name = "mailing_configuracao")
@Getter
@Setter
@NoArgsConstructor
public class ConfiguracaoMailing {

    @Id
    @Column(name = "unidade_id")
    private Long unidadeId;

    @Column(name = "limite_por_minuto", nullable = false)
    private int limitePorMinuto;

    @Column(name = "limite_por_hora", nullable = false)
    private int limitePorHora;

    /** Na pagina de preferencias, o contato pode trocar a propria categoria (area de interesse). */
    @Column(name = "permitir_troca_categoria", nullable = false)
    private boolean permitirTrocaCategoria;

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
