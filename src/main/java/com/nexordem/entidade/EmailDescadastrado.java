package com.nexordem.entidade;

import java.io.Serializable;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Endereco que pediu para nao receber comunicados (campanhas) de uma empresa. E-mails da propria inscricao
 * continuam. O descadastro vale so para a empresa de onde veio o e-mail.
 */
@Entity
@Table(name = "email_descadastrado")
@Getter
@Setter
@NoArgsConstructor
public class EmailDescadastrado {

    @EmbeddedId
    private Chave chave;

    @Column(name = "descadastrado_em", nullable = false)
    private LocalDateTime descadastradoEm = LocalDateTime.now();

    public EmailDescadastrado(Long empresaId, String email) {
        this.chave = new Chave(empresaId, email);
    }

    public String getEmail() {
        return chave.getEmail();
    }

    @Embeddable
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class Chave implements Serializable {
        private static final long serialVersionUID = 1L;

        @Column(name = "empresa_id", nullable = false)
        private Long empresaId;

        @Column(length = 150, nullable = false)
        private String email;
    }
}
