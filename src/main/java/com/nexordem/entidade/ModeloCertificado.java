package com.nexordem.entidade;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.enumerator.TipoModeloCertificado;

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

/** Layout de certificado. unidade nula = disponivel para todas as unidades. */
@Entity
@Table(name = "modelo_certificado")
@Getter
@Setter
@NoArgsConstructor
public class ModeloCertificado extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidade_id")
    private Unidade unidade;

    /** Empresa dona do registro. */
    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(nullable = false, length = 150)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private TipoModeloCertificado tipo = TipoModeloCertificado.HTML;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OrientacaoCertificado orientacao = OrientacaoCertificado.PAISAGEM;

    @Column(name = "html_conteudo", columnDefinition = "text")
    private String htmlConteudo;

    @Column(name = "css_conteudo", columnDefinition = "text")
    private String cssConteudo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "imagem_fundo_arquivo_id")
    private Arquivo imagemFundo;

    /** JSON (fase 7): [{variavel, x, y, largura, fonte, tamanho, cor, alinhamento, negrito}] em %. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "campos_posicionados", columnDefinition = "jsonb")
    private String camposPosicionados;

    @Column(name = "verso_html", columnDefinition = "text")
    private String versoHtml;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(nullable = false)
    private boolean padrao;
}
