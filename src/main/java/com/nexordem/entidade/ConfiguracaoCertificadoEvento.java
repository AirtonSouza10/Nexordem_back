package com.nexordem.entidade;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.enumerator.CargaEquipe;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Certificados de um evento: modelos, textos, assinaturas e regras. Sem linha = valores padrao. */
@Entity
@Table(name = "configuracao_certificado_evento")
@Getter
@Setter
@NoArgsConstructor
public class ConfiguracaoCertificadoEvento {

    @Id
    @Column(name = "evento_id")
    private Long eventoId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "modelo_participante_id")
    private ModeloCertificado modeloParticipante;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "modelo_palestrante_id")
    private ModeloCertificado modeloPalestrante;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "modelo_organizador_id")
    private ModeloCertificado modeloOrganizador;

    /** Template do editor visual (tem precedencia sobre o modelo antigo do mesmo tipo). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_participante_id")
    private CertificadoTemplate templateParticipante;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_palestrante_id")
    private CertificadoTemplate templatePalestrante;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_organizador_id")
    private CertificadoTemplate templateOrganizador;

    @Column(name = "texto_participante", columnDefinition = "text")
    private String textoParticipante;

    @Column(name = "texto_palestrante", columnDefinition = "text")
    private String textoPalestrante;

    @Column(name = "texto_organizador", columnDefinition = "text")
    private String textoOrganizador;

    /** JSON: [{nome, cargo, arquivoId}]. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String assinaturas;

    /** Termo de posse: texto do periodo ({{posse.mandato}}); vazio = "para o ano de {ano da posse}". */
    @Column(name = "posse_mandato", length = 120)
    private String posseMandato;

    @Column(name = "incluir_verso", nullable = false)
    private boolean incluirVerso;

    @Enumerated(EnumType.STRING)
    @Column(name = "carga_equipe", nullable = false, length = 20)
    private CargaEquipe cargaEquipe = CargaEquipe.SESSAO_OU_EVENTO;

    @Column(name = "emitir_ao_finalizar", nullable = false)
    private boolean emitirAoFinalizar;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    public ConfiguracaoCertificadoEvento(Long eventoId) {
        this.eventoId = eventoId;
    }

    @PrePersist
    void aoCriar() {
        criadoEm = LocalDateTime.now();
        atualizadoEm = criadoEm;
    }

    @PreUpdate
    void aoAtualizar() {
        atualizadoEm = LocalDateTime.now();
    }
}
