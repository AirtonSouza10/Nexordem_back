package com.nexordem.entidade;

import java.io.Serializable;
import java.time.LocalDateTime;

import com.nexordem.enumerator.FinalidadeEmailEvento;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** E-mail automatico ligado ou desligado num evento. Sem linha = ligado (padrao de toda finalidade). */
@Entity
@Table(name = "evento_email_automatico")
@IdClass(EventoEmailAutomatico.Chave.class)
@Getter
@Setter
@NoArgsConstructor
public class EventoEmailAutomatico {

    /** Chave composta (evento, finalidade). */
    @Getter
    @Setter
    @NoArgsConstructor
    @lombok.AllArgsConstructor
    @lombok.EqualsAndHashCode
    public static class Chave implements Serializable {
        private Long eventoId;
        private FinalidadeEmailEvento finalidade;
    }

    @Id
    @Column(name = "evento_id")
    private Long eventoId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private FinalidadeEmailEvento finalidade;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    public EventoEmailAutomatico(Long eventoId, FinalidadeEmailEvento finalidade, boolean ativo) {
        this.eventoId = eventoId;
        this.finalidade = finalidade;
        this.ativo = ativo;
    }

    @PrePersist
    @PreUpdate
    void aoGravar() {
        atualizadoEm = LocalDateTime.now();
    }
}
