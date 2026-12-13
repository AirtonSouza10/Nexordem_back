package com.nexordem.entidade;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Acesso de um usuario (MEMBRO) a um sistema: o perfil dele ali e se esta ativo (tabela usuario_sistema). */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AcessoSistema implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(nullable = false, length = 40)
    private String perfil;

    @Column(nullable = false)
    private boolean ativo = true;
}
