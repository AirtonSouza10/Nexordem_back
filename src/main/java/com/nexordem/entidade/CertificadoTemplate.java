package com.nexordem.entidade;

import java.time.LocalDateTime;
import java.util.UUID;

import com.nexordem.enumerator.CategoriaCertificado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.mailing.enumerator.ModoEdicao;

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
 * Template de certificado do editor visual: design em JSON (versao atual aqui; historico em
 * certificado_template_versao). unidade nula = do sistema; evento preenchido = personalizacao de um evento.
 */
@Entity
@Table(name = "certificado_template")
@Getter
@Setter
@NoArgsConstructor
public class CertificadoTemplate extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidade_id")
    private Unidade unidade;

    /** Empresa dona do registro; nula nos itens de fabrica (compartilhados por todas, so leitura). */
    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(name = "evento_id")
    private Long eventoId;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(length = 300)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategoriaCertificado categoria = CategoriaCertificado.PARTICIPACAO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OrientacaoCertificado orientacao = OrientacaoCertificado.PAISAGEM;

    @Enumerated(EnumType.STRING)
    @Column(name = "modo_edicao", nullable = false, length = 20)
    private ModoEdicao modoEdicao = ModoEdicao.LIVRE;

    private boolean fabrica;

    @Column(length = 60)
    private String chave;

    private boolean ativo = true;

    @Column(name = "arquivado_em")
    private LocalDateTime arquivadoEm;

    @Column(name = "versao_atual", nullable = false)
    private int versaoAtual = 1;

    @Column(name = "design_json", nullable = false, columnDefinition = "text")
    private String designJson;

    @Column(name = "miniatura_arquivo_id")
    private UUID miniaturaArquivoId;

    /** Versao do design que a miniatura mostra (nula: ainda nao gerada). */
    @Column(name = "miniatura_versao")
    private Integer miniaturaVersao;
    /** Modelos de fabrica: hash do arquivo de origem (atualiza na subida quando muda). */
    @Column(name = "hash_origem", length = 64)
    private String hashOrigem;
    @Column(name = "origem_id")
    private Long origemId;

    @Column(name = "modelo_legado_id")
    private Long modeloLegadoId;

    /** Relatorio da conversao de um modelo antigo (JSON: similaridade e avisos). */
    @Column(name = "migracao", columnDefinition = "text")
    private String migracao;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Column(name = "atualizado_por")
    private Long atualizadoPor;

    /** De fabrica (sem empresa) ou da empresa informada. */
    public boolean visivelPara(Long empresa) {
        return empresaId == null || empresaId.equals(empresa);
    }
}
