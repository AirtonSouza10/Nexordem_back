package com.nexordem.mailing.entidade;

import java.time.LocalDateTime;

import com.nexordem.entidade.EntidadeBase;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Inscricao feita no formulario publico, esperando o clique no link de confirmacao. */
@Entity
@Table(name = "mailing_inscricao_pendente")
@Getter
@Setter
@NoArgsConstructor
public class InscricaoPendenteMailing extends EntidadeBase {

    @Column(name = "unidade_id", nullable = false)
    private Long unidadeId;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(name = "categoria_id", nullable = false)
    private Long categoriaId;

    @Column(nullable = false, length = 64, unique = true)
    private String token;

    @Column(length = 64)
    private String ip;

    @Column(name = "confirmado_em")
    private LocalDateTime confirmadoEm;
}
