package com.nexordem.enumerator;

public enum Perfil {
    SUPER_ADMIN,
    GESTOR,
    PRESIDENTE_COMISSAO;

    /** Nome da authority usada pelo Spring Security (ROLE_ + perfil), como no JWTSpring3. */
    public String getRole() {
        return "ROLE_" + name();
    }
}
