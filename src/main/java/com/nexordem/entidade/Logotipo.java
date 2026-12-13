package com.nexordem.entidade;

import com.nexordem.enumerator.CorFundoLogotipo;
import com.nexordem.enumerator.FormatoLogotipo;
import com.nexordem.enumerator.VarianteLogotipo;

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
 * Logotipo do cliente. Sem unidade = logotipo geral do cliente. O do Nexordem e fixo e nao e cadastrado.
 * Regra: no maximo 1 padrao ativo por (unidade, variante) -- indice uk_logotipo_padrao.
 */
@Entity
@Table(name = "logotipo")
@Getter
@Setter
@NoArgsConstructor
public class Logotipo extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidade_id")
    private Unidade unidade;

    /** Empresa dona do registro. */
    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(nullable = false, length = 120)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VarianteLogotipo variante;

    /** Arquivo enviado (SVG ja sanitizado). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "arquivo_id", nullable = false)
    private Arquivo arquivo;

    /** PNG em alta resolucao para PDF e e-mail (gerado de SVG/WEBP; nulo quando o original ja serve). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "png_arquivo_id")
    private Arquivo pngArquivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 5)
    private FormatoLogotipo formato;

    @Column(name = "largura_px")
    private Integer larguraPx;

    @Column(name = "altura_px")
    private Integer alturaPx;

    @Enumerated(EnumType.STRING)
    @Column(name = "cor_fundo_recomendada", nullable = false, length = 10)
    private CorFundoLogotipo corFundoRecomendada = CorFundoLogotipo.CLARO;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(nullable = false)
    private boolean padrao;

    @Column(name = "criado_por")
    private Long criadoPor;

    /** Arquivo para PDF/e-mail: o PNG gerado ou, se nao houver, o original (PNG/JPG). */
    public Arquivo arquivoParaImpressao() {
        return pngArquivo != null ? pngArquivo : arquivo;
    }
}
