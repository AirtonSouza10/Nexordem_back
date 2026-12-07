package com.nexordem.entidade;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Quais e-mails automaticos o evento manda. Sem registro, todos ligados. */
@Entity
@Table(name = "configuracao_email_evento")
@Getter
@Setter
@NoArgsConstructor
public class ConfiguracaoEmailEvento {

    @Id
    @Column(name = "evento_id")
    private Long eventoId;

    @Column(name = "inscricao_recebida", nullable = false)
    private boolean inscricaoRecebida = true;

    @Column(nullable = false)
    private boolean confirmacao = true;

    @Column(name = "pagamento_confirmado", nullable = false)
    private boolean pagamentoConfirmado = true;

    @Column(name = "vaga_liberada", nullable = false)
    private boolean vagaLiberada = true;

    @Column(nullable = false)
    private boolean cancelamento = true;

    @Column(nullable = false)
    private boolean lembrete = true;

    @Column(name = "lembrete_dias_antes", nullable = false)
    private int lembreteDiasAntes = 2;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    public ConfiguracaoEmailEvento(Long eventoId) {
        this.eventoId = eventoId;
    }

    @PrePersist
    void aoCriar() {
        criadoEm = LocalDateTime.now();
        atualizadoEm = criadoEm;
    }

    @PreUpdate
    void aoAtualizar() {
        atualizadoEm = LocalDateTime.now();
    }
}
