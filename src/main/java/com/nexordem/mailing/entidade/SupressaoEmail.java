package com.nexordem.mailing.entidade;

import java.time.LocalDateTime;

import com.nexordem.mailing.enumerator.MotivoSupressao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** E-mail que nunca recebe campanhas da unidade (descadastro, bounce permanente, reclamacao ou manual). */
@Entity
@Table(name = "mailing_supressao")
@Getter
@Setter
@NoArgsConstructor
public class SupressaoEmail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "unidade_id", nullable = false)
    private Long unidadeId;

    /** Sempre normalizado (trim, minusculas). */
    @Column(nullable = false, length = 150)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private MotivoSupressao motivo;

    @Column(length = 300)
    private String observacao;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();
}
