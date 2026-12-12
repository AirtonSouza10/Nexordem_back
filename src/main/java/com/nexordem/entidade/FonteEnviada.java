package com.nexordem.entidade;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Fonte enviada por uma unidade para os certificados (com o aceite da licenca de uso). */
@Entity
@Table(name = "fonte_certificado")
@Getter
@Setter
@NoArgsConstructor
public class FonteEnviada extends EntidadeBase {

    @Column(name = "unidade_id", nullable = false)
    private Long unidadeId;

    @Column(nullable = false, length = 80)
    private String familia;

    private int peso = 400;

    @Column(nullable = false, length = 10)
    private String estilo = "normal";

    @Column(name = "arquivo_id", nullable = false)
    private UUID arquivoId;

    @Column(name = "licenca_aceita_por", nullable = false)
    private Long licencaAceitaPor;

    @Column(name = "licenca_aceita_em", nullable = false)
    private LocalDateTime licencaAceitaEm;

    private boolean ativo = true;
}
