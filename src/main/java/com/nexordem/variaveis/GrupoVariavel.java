package com.nexordem.variaveis;

/** Grupos do menu de variaveis dos editores, na ordem em que aparecem. */
public enum GrupoVariavel {
    CONTATO("Contato"), PARTICIPANTE("Participante"), EVENTO("Evento"), INSCRICAO("Inscrição"),
    PAGAMENTO("Pagamento"), CERTIFICADO("Certificado"), UNIDADE("Unidade"), LINKS("Links"), GERAL("Geral");

    private final String rotulo;

    GrupoVariavel(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}
