package com.nexordem.mailing.entidade;

import java.time.LocalDateTime;

import com.nexordem.entidade.EntidadeBase;
import com.nexordem.mailing.enumerator.StatusEnvioCampanha;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Um destinatario da campanha, gravado no disparo. */
@Entity
@Table(name = "mailing_campanha_envio")
@Getter
@Setter
@NoArgsConstructor
public class CampanhaEnvio extends EntidadeBase {

    @Column(name = "campanha_id", nullable = false)
    private Long campanhaId;

    @Column(name = "contato_id")
    private Long contatoId;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(length = 200)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusEnvioCampanha status = StatusEnvioCampanha.PENDENTE;

    @Column(nullable = false)
    private int tentativas;

    @Column(length = 500)
    private String erro;

    @Column(name = "email_mensagem_id")
    private Long emailMensagemId;

    @Column(name = "enviado_em")
    private LocalDateTime enviadoEm;

    @Column(name = "aberto_em")
    private LocalDateTime abertoEm;

    @Column(name = "total_aberturas", nullable = false)
    private int totalAberturas;

    @Column(name = "clicado_em")
    private LocalDateTime clicadoEm;

    @Column(name = "total_cliques", nullable = false)
    private int totalCliques;

    @Column(name = "descadastrado_em")
    private LocalDateTime descadastradoEm;

    @Column(name = "bounce_em")
    private LocalDateTime bounceEm;

    @Column(name = "token_rastreio", nullable = false, length = 64, unique = true)
    private String tokenRastreio;
}
