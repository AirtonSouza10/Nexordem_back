package com.nexordem.mailing.entidade;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.entidade.EntidadeBase;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Planilha de contatos ja lida (cabecalho + linhas em JSON), aguardando mapeamento e confirmacao. */
@Entity
@Table(name = "mailing_importacao")
@Getter
@Setter
@NoArgsConstructor
public class ImportacaoContatos extends EntidadeBase {

    public static final String ENVIADA = "ENVIADA";
    public static final String CONCLUIDA = "CONCLUIDA";

    @Column(name = "unidade_id", nullable = false)
    private Long unidadeId;

    @Column(name = "nome_arquivo", nullable = false, length = 200)
    private String nomeArquivo;

    /** JSON: ["Nome","E-mail",...] */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String cabecalho;

    /** JSON: [["Ana","ana@x.com"],...] */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String linhas;

    @Column(nullable = false, length = 12)
    private String status = ENVIADA;

    /** JSON do relatorio final (ResultadoImportacaoContatosDTO). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String relatorio;

    @Column(name = "criado_por")
    private Long criadoPor;
}
