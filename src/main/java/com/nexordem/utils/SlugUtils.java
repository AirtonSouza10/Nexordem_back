package com.nexordem.utils;

/** Gera o trecho da URL publica do evento a partir do titulo ("Curso de Processo Civil" -> "curso-de-processo-civil"). */
public final class SlugUtils {

    private static final int MAXIMO = 100;

    private SlugUtils() {
    }

    public static String gerar(String texto) {
        String base = TextoUtils.normalizar(texto == null ? "" : texto).replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (base.length() > MAXIMO) {
            base = base.substring(0, MAXIMO).replaceAll("-+$", "");
        }
        return base.isEmpty() ? "evento" : base;
    }
}
