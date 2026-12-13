package com.nexordem.hub.publico;

import com.nexordem.entidade.EntidadeBase;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Pedido de contato ou de demonstracao feito na pagina publica (landing). */
@Entity
@Table(name = "contato_comercial")
@Getter
@Setter
@NoArgsConstructor
public class ContatoComercial extends EntidadeBase {

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(length = 30)
    private String telefone;

    @Column(length = 150)
    private String organizacao;

    @Column(name = "sistema_codigo", length = 60)
    private String sistemaCodigo;

    @Column(nullable = false, length = 2000)
    private String mensagem;

    @Column(length = 64)
    private String ip;
}
