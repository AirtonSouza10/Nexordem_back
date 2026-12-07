package com.nexordem.entidade;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.enumerator.OrigemInscricao;
import com.nexordem.enumerator.StatusComprovante;
import com.nexordem.enumerator.StatusInscricao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Inscricao de uma pessoa num evento, com o calculo de preco congelado no momento da inscricao. */
@Entity
@Table(name = "inscricao_evento")
@Getter
@Setter
@NoArgsConstructor
public class InscricaoEvento extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evento_id", nullable = false)
    private Evento evento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pessoa_id", nullable = false)
    private Pessoa pessoa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private CategoriaParticipante categoria;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lote_id")
    private LoteIngresso lote;

    @Column(nullable = false, length = 12, unique = true)
    private String codigo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrigemInscricao origem;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusInscricao status;

    @Column(name = "valor_base", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorBase = BigDecimal.ZERO;

    @Column(name = "valor_desconto", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorDesconto = BigDecimal.ZERO;

    @Column(name = "valor_final", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorFinal = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean isento;

    /** JSON: [{regraId, nome, tipo, valorRegra, valorDesconto}]. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "regras_aplicadas", columnDefinition = "jsonb")
    private String regrasAplicadas;

    /** true depois que o uso das regras aplicadas foi contado (na confirmacao); volta a false no cancelamento. */
    @Column(name = "usos_consumidos", nullable = false)
    private boolean usosConsumidos;

    @Column(name = "cupom_informado", length = 30)
    private String cupomInformado;

    @Column(name = "exige_comprovante", nullable = false)
    private boolean exigeComprovante;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comprovante_arquivo_id")
    private Arquivo comprovante;

    @Enumerated(EnumType.STRING)
    @Column(name = "comprovante_status", length = 10)
    private StatusComprovante comprovanteStatus;

    @Column(name = "comprovante_observacao", length = 300)
    private String comprovanteObservacao;

    /** JSON: {perguntaId: resposta}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "respostas_formulario", columnDefinition = "jsonb")
    private String respostasFormulario;

    @Column(name = "aceite_lgpd", nullable = false)
    private boolean aceiteLgpd;

    @Column(name = "data_aceite")
    private LocalDateTime dataAceite;

    @Column(name = "data_inscricao", nullable = false)
    private LocalDateTime dataInscricao = LocalDateTime.now();

    @Column(name = "confirmada_em")
    private LocalDateTime confirmadaEm;

    @Column(name = "cancelada_em")
    private LocalDateTime canceladaEm;

    @Column(name = "motivo_cancelamento", length = 500)
    private String motivoCancelamento;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Version
    @Column(nullable = false)
    private long versao;
}
