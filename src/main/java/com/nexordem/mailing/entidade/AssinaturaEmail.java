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

/**
 * Assinatura de e-mail. Sem usuario = assinatura da unidade (gestores mantem); com usuario = pessoal.
 * O HTML e copiado para o e-mail quando o bloco e inserido, entao altera-la nao muda e-mails ja montados.
 */
@Entity
@Table(name = "mailing_assinatura")
@Getter
@Setter
@NoArgsConstructor
public class AssinaturaEmail extends EntidadeBase {

    @Column(name = "unidade_id", nullable = false)
    private Long unidadeId;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(nullable = false, length = 80)
    private String nome;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conteudo_json", nullable = false, columnDefinition = "jsonb")
    private String conteudoJson;

    @Column(nullable = false, columnDefinition = "text")
    private String html;

    @Column(nullable = false)
    private boolean padrao;

    @Column(name = "criado_por")
    private Long criadoPor;

    public boolean isDaUnidade() {
        return usuarioId == null;
    }
}
