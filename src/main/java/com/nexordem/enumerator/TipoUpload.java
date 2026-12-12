package com.nexordem.enumerator;

import java.util.Set;

/** Tipos de arquivo aceitos em cada upload. Limites: imagens ate 5 MB, PDF ate 10 MB. */
public enum TipoUpload {
    IMAGEM(Set.of("image/png", "image/jpeg", "image/webp")),
    PDF(Set.of("application/pdf")),
    IMAGEM_OU_PDF(Set.of("image/png", "image/jpeg", "image/webp", "application/pdf")),
    /** Logotipos: imagens e SVG (o SVG precisa chegar ja sanitizado, ver LogotipoService). */
    LOGOTIPO(Set.of("image/png", "image/jpeg", "image/webp", "image/svg+xml")),
    /** Fontes do editor de certificados (TTF, OTF, WOFF ou WOFF2). */
    FONTE(Set.of("font/ttf", "font/otf", "font/woff", "font/woff2"));

    private static final long MB = 1024L * 1024;

    private final Set<String> tipos;

    TipoUpload(Set<String> tipos) {
        this.tipos = tipos;
    }

    public boolean aceita(String contentType) {
        return tipos.contains(contentType);
    }

    public static long tamanhoMaximo(String contentType) {
        return "application/pdf".equals(contentType) ? 10 * MB : 5 * MB;
    }
}
