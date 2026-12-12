package com.nexordem.entidade;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Versao imutavel do design de um template de certificado (uma por salvamento). */
@Entity
@Table(name = "certificado_template_versao")
@Getter
@Setter
@NoArgsConstructor
public class CertificadoTemplateVersao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "template_id", nullable = false)
    private Long templateId;

    @Column(nullable = false)
    private int versao;

    @Column(name = "versao_formato", nullable = false)
    private int versaoFormato;

    @Column(name = "design_json", nullable = false, columnDefinition = "text")
    private String designJson;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();
}
