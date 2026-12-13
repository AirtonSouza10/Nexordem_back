package com.nexordem.enumerator;

public enum Perfil {
    /**
     * Dono da plataforma (hub): cadastra empresas, libera sistemas e cria o primeiro administrador de cada empresa.
     * Nao pertence a nenhuma empresa e nao acessa os dados internos delas.
     */
    ADMIN_MASTER,
    /** Administrador da empresa (gerencia usuarios e unidades da empresa e tem acesso total aos sistemas dela). */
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
