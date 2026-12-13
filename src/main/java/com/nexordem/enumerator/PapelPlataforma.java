package com.nexordem.enumerator;

/** Papel do usuario na plataforma (hub), independente do perfil dentro de cada sistema. */
public enum PapelPlataforma {
    /** Dono da plataforma: sem empresa, so o painel master. */
    ADMIN_MASTER,
    /** Administrador da empresa: gerencia usuarios e unidades e tem acesso total aos sistemas liberados. */
    ADMIN_EMPRESA,
    /** Usuario comum: acessa os sistemas que recebeu, com o perfil de cada um. */
    MEMBRO;

    /** Papel que corresponde ao perfil antigo (unico) do usuario. */
    public static PapelPlataforma doPerfil(Perfil perfil) {
        return switch (perfil) {
            case ADMIN_MASTER -> ADMIN_MASTER;
            case SUPER_ADMIN -> ADMIN_EMPRESA;
            default -> MEMBRO;
        };
    }
}
