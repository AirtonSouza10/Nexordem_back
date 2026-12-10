package com.nexordem.mailing.entidade;

import com.nexordem.entidade.EntidadeBase;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Categoria (area de interesse) de contatos do mailing. Nome unico por unidade, sem diferenciar acentos. */
@Entity
@Table(name = "mailing_categoria")
@Getter
@Setter
@NoArgsConstructor
public class CategoriaContato extends EntidadeBase {

    @Column(name = "unidade_id", nullable = false)
    private Long unidadeId;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(name = "nome_normalizado", nullable = false, length = 80)
    private String nomeNormalizado;

    @Column(length = 300)
    private String descricao;

    @Column(nullable = false, length = 7)
    private String cor = "#12A594";

    @Column(nullable = false)
    private boolean ativo = true;
}
