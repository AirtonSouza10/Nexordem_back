package com.nexordem.entidade;

import com.nexordem.enumerator.FinalidadeEmail;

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

/** Modelo de e-mail com variaveis {{...}}. Sem unidade = vale para o sistema todo. */
@Entity
@Table(name = "modelo_email")
@Getter
@Setter
@NoArgsConstructor
public class ModeloEmail extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidade_id")
    private Unidade unidade;

    /** Empresa dona do registro. */
    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(nullable = false, length = 120)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FinalidadeEmail finalidade;

    @Column(nullable = false, length = 200)
    private String assunto;

    @Column(name = "corpo_html", nullable = false, columnDefinition = "text")
    private String corpoHtml;

    @Column(nullable = false)
    private boolean ativo = true;

    /** Modelo que veio com o sistema (nao pode ser excluido, so editado). */
    @Column(nullable = false)
    private boolean padrao;

    /** Feito no editor visual do mailing: corpoHtml e um documento completo (sem o layout padrao). */
    @Column(nullable = false)
    private boolean visual;

    /** Estado do editor visual, para reabrir. */
    @Column(name = "editor_json", columnDefinition = "text")
    private String editorJson;

    /** Texto do modelo simples guardado ao passar para o editor visual (volta se o visual for desfeito). */
    @Column(name = "corpo_simples", columnDefinition = "text")
    private String corpoSimples;

    /** Migrado para os templates: continua guardado, mas nao e mais escolhido nos envios. */
    @Column(name = "migrado_em")
    private java.time.LocalDateTime migradoEm;

    /** Template principal criado na migracao (nulo quando o template de fabrica o substituiu). */
    @Column(name = "template_id")
    private Long templateId;

    public boolean isMigrado() {
        return migradoEm != null;
    }
}
