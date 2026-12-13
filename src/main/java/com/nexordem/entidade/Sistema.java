package com.nexordem.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Sistema (produto) do hub. O codigo e estavel e usado no codigo do back e do front; nome, textos, icone e cor sao
 * editados pelo administrador master.
 */
@Entity
@Table(name = "sistema")
@Getter
@Setter
@NoArgsConstructor
public class Sistema extends EntidadeBase {

    /** O sistema atual inteiro: comissoes, eventos, certificados e mailing. */
    public static final String GESTAO_COMISSOES_EVENTOS = "GESTAO_COMISSOES_EVENTOS";
    /** Id fixo (V31) do sistema GESTAO_COMISSOES_EVENTOS. */
    public static final Long ID_GESTAO_COMISSOES_EVENTOS = 1L;

    @Column(nullable = false, length = 50, unique = true, updatable = false)
    private String codigo;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(name = "descricao_curta", nullable = false, length = 200)
    private String descricaoCurta;

    @Column(name = "descricao_longa", columnDefinition = "text")
    private String descricaoLonga;

    /** Nome do icone (Material Symbols). */
    @Column(nullable = false, length = 50)
    private String icone;

    /** Cor em hexadecimal (#RRGGBB). */
    @Column(nullable = false, length = 7, columnDefinition = "bpchar(7)")
    private String cor;

    /** Rota do front onde o sistema comeca. */
    @Column(name = "rota_entrada", nullable = false, length = 100)
    private String rotaEntrada;

    @Column(nullable = false)
    private boolean ativo = true;

    /** Aparece no catalogo da landing page. */
    @Column(name = "na_landing", nullable = false)
    private boolean naLanding = true;

    @Column(nullable = false)
    private int ordem;
}
