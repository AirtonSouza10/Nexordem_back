package com.nexordem.entidade;

import java.io.Serializable;
import java.util.EnumSet;
import java.util.Set;

import com.nexordem.enumerator.Cargo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tipo de pessoa cadastravel (Advogado, Estudante, Membro ouvinte, ...).
 * As regras de cargo vem daqui: o cargo padrao do tipo e, se permitido, os cargos de diretoria.
 * Cargo MEMBRO e de diretoria exigem OAB.
 */
@Entity
@Table(name = "tipo_pessoa")
@Getter
@Setter
@NoArgsConstructor
public class TipoPessoa extends EntidadeBase implements Serializable {

    public static final String ADVOGADO = "ADVOGADO";
    public static final String ESTUDANTE = "ESTUDANTE";
    public static final String MEMBRO_OUVINTE = "MEMBRO_OUVINTE";
    public static final Set<Cargo> CARGOS_PADRAO = EnumSet.of(Cargo.MEMBRO, Cargo.ESTUDANTE, Cargo.OUVINTE);

    /** Empresa dona do registro. */
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    /** Unico dentro da empresa; os tipos base (ADVOGADO, ESTUDANTE, MEMBRO_OUVINTE) existem em todas. */
    @Column(nullable = false, length = 30)
    private String codigo;

    @Column(nullable = false, length = 60)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(name = "cargo_padrao", nullable = false, length = 30)
    private Cargo cargoPadrao;

    @Column(name = "permite_diretoria", nullable = false)
    private boolean permiteDiretoria;

    /** Aparece no formulario publico de inscricao. */
    @Column(nullable = false)
    private boolean publico = true;

    /** Tipos base: nao podem ser inativados nem ter as regras alteradas. */
    @Column(nullable = false)
    private boolean sistema;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(nullable = false)
    private int ordem = 100;

    public static TipoPessoa novo(String codigo, String nome, Cargo cargoPadrao, boolean permiteDiretoria) {
        TipoPessoa t = new TipoPessoa();
        t.setCodigo(codigo);
        t.setNome(nome);
        t.setCargoPadrao(cargoPadrao);
        t.setPermiteDiretoria(permiteDiretoria);
        return t;
    }

    /** Cargos que pessoas deste tipo podem ocupar numa comissao. */
    public Set<Cargo> cargosPermitidos() {
        Set<Cargo> cargos = EnumSet.of(cargoPadrao);
        if (permiteDiretoria) {
            cargos.addAll(Cargo.DIRETORIA);
        }
        return cargos;
    }

    /** Pessoas deste tipo precisam de OAB (e o CPF passa a ser opcional quando a OAB e informada). */
    public boolean exigeOab() {
        return cargoPadrao == Cargo.MEMBRO;
    }

    public boolean isEstudante() {
        return cargoPadrao == Cargo.ESTUDANTE;
    }
}
