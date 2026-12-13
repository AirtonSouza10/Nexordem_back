package com.nexordem.entidade;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import com.nexordem.enumerator.CriterioDesconto;
import com.nexordem.enumerator.TipoDesconto;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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

/**
 * Regra de desconto ou isencao. Com evento: vale para o evento. Sem evento: modelo reaproveitavel
 * (da unidade, ou do sistema todo quando a unidade e nula), copiado para os eventos.
 */
@Entity
@Table(name = "regra_desconto")
@Getter
@Setter
@NoArgsConstructor
public class RegraDesconto extends EntidadeBase {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "evento_id")
    private Evento evento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidade_id")
    private Unidade unidade;

    /** Empresa dona do registro. */
    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(nullable = false, length = 120)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoDesconto tipo;

    /** Percentual (0-100] ou valor em reais; nulo na isencao. */
    @Column(precision = 12, scale = 2)
    private BigDecimal valor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CriterioDesconto criterio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id")
    private CategoriaParticipante categoria;

    @Column(name = "codigo_cupom", length = 30)
    private String codigoCupom;

    /** MEMBRO_COMISSAO: comissao especifica; nulo = qualquer comissao da unidade do evento. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comissao_id")
    private Comissao comissao;

    /** Nulo = sem limite. Em PRIMEIROS_N e o N. */
    @Column(name = "limite_usos")
    private Integer limiteUsos;

    @Column(name = "usos_realizados", nullable = false)
    private int usosRealizados;

    @Column(name = "inicio_vigencia")
    private LocalDateTime inicioVigencia;

    @Column(name = "fim_vigencia")
    private LocalDateTime fimVigencia;

    @Column(name = "exige_comprovante", nullable = false)
    private boolean exigeComprovante;

    @Column(nullable = false)
    private boolean cumulativa;

    /** Maior prioridade aplica primeiro (cumulativas) e desempata (nao cumulativas). */
    @Column(nullable = false)
    private int prioridade;

    @Column(nullable = false)
    private boolean ativo = true;

    @Version
    @Column(nullable = false)
    private long versao;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "regra_desconto_cpf", joinColumns = @JoinColumn(name = "regra_id"))
    @Column(name = "cpf", length = 11, columnDefinition = "bpchar(11)")
    private Set<String> cpfs = new HashSet<>();
}
