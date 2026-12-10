package com.nexordem.mailing.entidade;

import java.time.LocalDateTime;

import com.nexordem.entidade.EntidadeBase;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Remetente que as campanhas da unidade podem usar, depois de confirmado pelo link enviado ao endereco. */
@Entity
@Table(name = "mailing_remetente")
@Getter
@Setter
@NoArgsConstructor
public class RemetenteMailing extends EntidadeBase {

    @Column(name = "unidade_id", nullable = false)
    private Long unidadeId;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(nullable = false)
    private boolean verificado;

    @Column(name = "verificado_em")
    private LocalDateTime verificadoEm;

    @Column(name = "token_verificacao", length = 64)
    private String tokenVerificacao;

    @Column(name = "verificacao_enviada_em")
    private LocalDateTime verificacaoEnviadaEm;

    @Column(name = "criado_por")
    private Long criadoPor;
}
