package com.nexordem.entidade;


import jakarta.persistence.JoinColumns;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pessoa")
@Getter
@Setter
@NoArgsConstructor
public class Pessoa extends EntidadeBase {

    /**
     * Empresa dona do cadastro. CPF e OAB sao unicos dentro da empresa. A coluna e gravada pelo {@link #tipo} (o tipo
     * e sempre da mesma empresa da pessoa: chave estrangeira empresa_id + codigo).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false, insertable = false, updatable = false)
    private Empresa empresa;

    @Column(name = "nome_completo", nullable = false, length = 200)
    private String nomeCompleto;

    /** Somente digitos. Opcional para advogado com OAB. */
    @Column(length = 11, columnDefinition = "bpchar(11)")
    private String cpf;

    @Column(name = "oab_numero", length = 20)
    private String oabNumero;

    @Column(name = "oab_uf", nullable = false, length = 2, columnDefinition = "bpchar(2)")
    private String oabUf = "DF";

    @Column(length = 150)
    private String email;

    @Column(length = 20)
    private String telefone;

    @ManyToOne(optional = false)
    @JoinColumns({
            @JoinColumn(name = "empresa_id", referencedColumnName = "empresa_id", nullable = false),
            @JoinColumn(name = "tipo", referencedColumnName = "codigo", nullable = false) })
    private TipoPessoa tipo;

    @Column(name = "licenciado_oab", nullable = false)
    private boolean licenciadoOab = false;

    @Column(name = "instituicao_ensino", length = 200)
    private String instituicaoEnsino;

    @Column(nullable = false)
    private boolean ativo = true;
}
