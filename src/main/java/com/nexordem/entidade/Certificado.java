package com.nexordem.entidade;

import java.time.LocalDateTime;

import com.nexordem.enumerator.StatusCertificado;
import com.nexordem.enumerator.TipoCertificado;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Certificado emitido. O PDF fica no storage (arquivo) com o hash SHA-256; a validacao publica usa o codigo. */
@Entity
@Table(name = "certificado")
@Getter
@Setter
@NoArgsConstructor
public class Certificado extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evento_id", nullable = false)
    private Evento evento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pessoa_id", nullable = false)
    private Pessoa pessoa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inscricao_id")
    private InscricaoEvento inscricao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipe_id")
    private EquipeEvento equipe;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private TipoCertificado tipo;

    /** Funcao impressa (palestrante, organizadora, mediador...). Nulo para participante. */
    @Column(length = 100)
    private String funcao;

    @Column(name = "codigo_validacao", nullable = false, length = 20, unique = true)
    private String codigoValidacao;

    /** Minutos. */
    @Column(name = "carga_horaria", nullable = false)
    private int cargaHoraria;

    /** Nome como saiu no PDF (a validacao mostra este, mesmo que o cadastro mude depois). */
    @Column(name = "nome_impresso", nullable = false, length = 200)
    private String nomeImpresso;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "arquivo_id")
    private Arquivo arquivo;

    @Column(name = "hash_arquivo", length = 64, columnDefinition = "bpchar(64)")
    private String hashArquivo;

    /** Versao do template do editor visual com que o PDF saiu (nula: modelo antigo ou emitido antes). */
    @Column(name = "template_versao_id")
    private Long templateVersaoId;

    @Column(nullable = false)
    private int versao = 1;

    /** Termo de posse: a comissao impressa (id e nome do momento da emissao). Nulo nos certificados comuns. */
    @Column(name = "posse_comissao_id")
    private Long posseComissaoId;

    @Column(name = "posse_comissao_nome", length = 200)
    private String posseComissaoNome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private StatusCertificado status = StatusCertificado.VALIDO;

    @Column(name = "motivo_revogacao", length = 500)
    private String motivoRevogacao;

    @Column(name = "revogado_em")
    private LocalDateTime revogadoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "substituido_por_id")
    private Certificado substituidoPor;

    @Column(name = "emitido_em", nullable = false)
    private LocalDateTime emitidoEm;

    @Column(name = "emitido_por")
    private Long emitidoPor;

    @Column(name = "enviado_por_email_em")
    private LocalDateTime enviadoPorEmailEm;
}
