package com.nexordem.entidade;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Endereco que pediu para nao receber comunicados (campanhas). E-mails da propria inscricao continuam. */
@Entity
@Table(name = "email_descadastrado")
@Getter
@Setter
@NoArgsConstructor
public class EmailDescadastrado {

    @Id
    @Column(length = 150)
    private String email;

    @Column(name = "descadastrado_em", nullable = false)
    private LocalDateTime descadastradoEm = LocalDateTime.now();

    public EmailDescadastrado(String email) {
        this.email = email;
    }
}
