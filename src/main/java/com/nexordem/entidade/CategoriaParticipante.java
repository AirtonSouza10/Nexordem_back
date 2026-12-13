package com.nexordem.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Categoria escolhida na inscricao de evento (advogado, estudante...). Cadastro global. */
@Entity
@Table(name = "categoria_participante")
@Getter
@Setter
@NoArgsConstructor
public class CategoriaParticipante extends EntidadeBase {

    /** Empresa dona do registro. */
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(nullable = false, length = 30)
    private String codigo;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(length = 300)
    private String descricao;

    @Column(name = "exige_comprovante", nullable = false)
    private boolean exigeComprovante;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(nullable = false)
    private int ordem = 100;
}
