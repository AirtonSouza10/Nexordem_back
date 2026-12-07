package com.nexordem.entidade;

import com.nexordem.enumerator.FuncaoEquipe;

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

/** Integrante da equipe do evento (organizador, palestrante, apoio...). Nao precisa se inscrever. */
@Entity
@Table(name = "equipe_evento")
@Getter
@Setter
@NoArgsConstructor
public class EquipeEvento extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evento_id", nullable = false)
    private Evento evento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pessoa_id", nullable = false)
    private Pessoa pessoa;

    /** Sessao especifica (ex.: palestrante de um painel). Nulo = evento todo. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sessao_id")
    private SessaoEvento sessao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FuncaoEquipe funcao;

    @Column(name = "funcao_descricao", length = 100)
    private String funcaoDescricao;

    @Column(name = "mini_curriculo", columnDefinition = "text")
    private String miniCurriculo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "foto_arquivo_id")
    private Arquivo foto;

    @Column(name = "exibir_na_pagina_publica", nullable = false)
    private boolean exibirNaPaginaPublica = true;

    /** Usuario do sistema ligado a esta funcao (organizador/check-in acessam o evento por aqui). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false)
    private int ordem;
}
