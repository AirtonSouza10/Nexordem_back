package com.nexordem.mailing.entidade;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.entidade.EntidadeBase;
import com.nexordem.mailing.enumerator.BaseLegalLgpd;
import com.nexordem.mailing.enumerator.OrigemContato;
import com.nexordem.mailing.enumerator.StatusContato;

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

/**
 * Contato do mailing. Pertence a exatamente uma categoria (trocar a categoria = mover o contato) e o e-mail
 * aparece uma unica vez por unidade.
 */
@Entity
@Table(name = "mailing_contato")
@Getter
@Setter
@NoArgsConstructor
public class Contato extends EntidadeBase {

    @Column(name = "unidade_id", nullable = false)
    private Long unidadeId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private CategoriaContato categoria;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(name = "email_normalizado", nullable = false, length = 150)
    private String emailNormalizado;

    @Column(length = 30)
    private String telefone;

    @Column(length = 200)
    private String organizacao;

    @Column(length = 120)
    private String cargo;

    @Column(length = 120)
    private String cidade;

    @Column(length = 2)
    private String uf;

    @Column(name = "pessoa_id")
    private Long pessoaId;

    /** JSON objeto chave/valor (texto), usado como {{contato.chave}} no e-mail. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "campos_extras", nullable = false, columnDefinition = "jsonb")
    private String camposExtras = "{}";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private StatusContato status = StatusContato.ATIVO;

    @Enumerated(EnumType.STRING)
    @Column(name = "base_legal_lgpd", nullable = false, length = 20)
    private BaseLegalLgpd baseLegalLgpd;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private OrigemContato origem;

    @Column(name = "consentimento_em")
    private LocalDateTime consentimentoEm;

    @Column(name = "descadastrado_em")
    private LocalDateTime descadastradoEm;

    @Column(name = "motivo_descadastro", length = 300)
    private String motivoDescadastro;

    @Column(name = "criado_por")
    private Long criadoPor;
}
