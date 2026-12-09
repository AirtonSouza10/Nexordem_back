package com.nexordem.mailing.entidade;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Conteudo de uma versao anterior do template. */
@Entity
@Table(name = "mailing_template_versao")
@Getter
@Setter
@NoArgsConstructor
public class TemplateMailingVersao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "template_id", nullable = false)
    private Long templateId;

    @Column(nullable = false)
    private int versao;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conteudo_json", columnDefinition = "jsonb")
    private String conteudoJson;

    @Column(columnDefinition = "text")
    private String mjml;

    @Column(name = "html_compilado", nullable = false, columnDefinition = "text")
    private String htmlCompilado;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();
}
