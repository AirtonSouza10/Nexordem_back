package com.nexordem.enumerator;

/** De onde veio o template de um e-mail do evento (ordem da resolucao). */
public enum OrigemTemplateEmail {
    /** Personalizado para o evento. */
    EVENTO("Personalizado para este evento"),
    /** Padrao da unidade organizadora. */
    UNIDADE("Padrão da unidade"),
    /** Padrao do sistema. */
    SISTEMA("Padrão do sistema"),
    /** Modelo antigo (Configurações > E-mails), enquanto nao ha template. */
    LEGADO("Modelo antigo");

    private final String rotulo;

    OrigemTemplateEmail(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}
