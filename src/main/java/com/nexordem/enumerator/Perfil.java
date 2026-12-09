package com.nexordem.enumerator;

public enum Perfil {
    SUPER_ADMIN,
    GESTOR,
    PRESIDENTE_COMISSAO,
    /** Acessa apenas os eventos em que esta na equipe (organizador ou check-in). */
    EQUIPE_EVENTO,
    /** Mailing das suas unidades (campanhas e contatos), sem acesso ao restante do sistema. */
    MARKETING;

    /** Nome da authority usada pelo Spring Security (ROLE_ + perfil), como no JWTSpring3. */
    public String getRole() {
        return "ROLE_" + name();
    }
}
