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

    @Column(nullable = false, length = 30, unique = true)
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
