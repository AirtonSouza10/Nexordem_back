package com.nexordem.entidade;

import java.util.UUID;

import com.nexordem.enumerator.SituacaoEmpresa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Empresa cliente do hub de sistemas. Tem as suas unidades e os seus usuarios, e acessa os sistemas liberados para
 * ela ({@link EmpresaSistema}). A OAB/DF e a empresa 1.
 */
@Entity
@Table(name = "empresa")
@Getter
@Setter
@NoArgsConstructor
public class Empresa extends EntidadeBase {

    /** Id da OAB/DF, a primeira empresa do hub (criada pela V31). */
    public static final long ID_OABDF = 1L;

    /** Razao social. */
    @Column(nullable = false, length = 150)
    private String nome;

    @Column(name = "nome_exibicao", nullable = false, length = 100)
    private String nomeExibicao;

    /** So digitos; opcional. */
    @Column(length = 14, columnDefinition = "bpchar(14)")
    private String cnpj;

    /** Identificador unico em URLs publicas (letras minusculas, digitos e hifen). */
    @Column(nullable = false, length = 60, unique = true)
    private String slug;

    @Column(name = "logotipo_arquivo_id")
    private UUID logotipoArquivoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SituacaoEmpresa situacao = SituacaoEmpresa.ATIVA;

    public boolean isAtiva() {
        return situacao == SituacaoEmpresa.ATIVA;
    }
}
