package com.nexordem.mailing.entidade;

import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.mailing.enumerator.EscopoTemplate;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.entidade.EntidadeBase;
import com.nexordem.mailing.enumerator.CategoriaTemplate;
import com.nexordem.mailing.enumerator.ModoEdicao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Template de e-mail do mailing. Sem unidade = global; {@code sistema} = de fabrica (carregado dos arquivos do
 * sistema, nao pode ser alterado nem apagado, so duplicado).
 */
@Entity
@Table(name = "mailing_template")
@Getter
@Setter
@NoArgsConstructor
public class TemplateMailing extends EntidadeBase {

    @Column(name = "unidade_id")
    private Long unidadeId;

    /** Empresa dona do registro; nula nos itens de fabrica (compartilhados por todas, so leitura). */
    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(length = 60)
    private String chave;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(length = 300)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CategoriaTemplate categoria;

    @Column(length = 250)
    private String assunto;

    @Column(name = "pre_header", length = 250)
    private String preHeader;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conteudo_json", columnDefinition = "jsonb")
    private String conteudoJson;

    @Column(columnDefinition = "text")
    private String mjml;

    @Column(name = "html_compilado", nullable = false, columnDefinition = "text")
    private String htmlCompilado;

    @Column(name = "thumbnail_url", length = 500)
    private String thumbnailUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "modo_edicao", nullable = false, length = 20)
    private ModoEdicao modoEdicao = ModoEdicao.LIVRE;

    @Column(nullable = false)
    private boolean sistema;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(nullable = false)
    private int versao = 1;

    @Column(name = "hash_origem", length = 64)
    private String hashOrigem;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EscopoTemplate escopo = EscopoTemplate.MAILING;

    /** Finalidade do e-mail do evento (obrigatoria nos transacionais). */
    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private FinalidadeEmailEvento finalidade;

    /** Template personalizado para um evento. */
    @Column(name = "evento_id")
    private Long eventoId;

    /** Padrao da finalidade no seu nivel (unidade, ou sistema quando unidadeId e nulo). */
    @Column(nullable = false)
    private boolean padrao;

    /** Modelo antigo (ModeloEmail) de onde este template veio na migracao. */
    @Column(name = "legado_modelo_id")
    private Long legadoModeloId;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Column(name = "atualizado_por")
    private Long atualizadoPor;

    public boolean isGlobal() {
        return unidadeId == null;
    }

    /** De fabrica (sem empresa) ou da empresa informada. */
    public boolean visivelPara(Long empresa) {
        return empresaId == null || empresaId.equals(empresa);
    }
}
