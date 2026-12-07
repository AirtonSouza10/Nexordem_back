package com.nexordem.entidade;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.enumerator.StatusEmissao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Emissao de certificados em lote, processada em segundo plano; a tela acompanha o progresso. */
@Entity
@Table(name = "emissao_certificados")
@Getter
@Setter
@NoArgsConstructor
public class EmissaoCertificados extends EntidadeBase {

    @Column(name = "evento_id", nullable = false)
    private Long eventoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private StatusEmissao status = StatusEmissao.PROCESSANDO;

    /** JSON: [{"inscricaoId":1},{"equipeId":2}]. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String alvos;

    @Column(nullable = false)
    private int total;

    @Column(nullable = false)
    private int processados;

    @Column(nullable = false)
    private int emitidos;

    @Column(nullable = false)
    private int falhas;

    /** JSON: [{"nome":"...","mensagem":"..."}]. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String erros;

    @Column(name = "enviar_email", nullable = false)
    private boolean enviarEmail;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Column(name = "concluida_em")
    private LocalDateTime concluidaEm;
}
