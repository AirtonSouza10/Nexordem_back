package com.nexordem.utils;

import java.text.Normalizer;
import java.util.Locale;

public final class TextoUtils {

    private TextoUtils() {
    }

    /** Remove acentos, espacos duplicados e converte para minusculas (usado em comparacoes de nome). */
    public static String normalizar(String texto) {
        if (texto == null) {
            return null;
        }
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public static String somenteDigitos(String texto) {
        return texto == null ? null : texto.replaceAll("\\D", "");
    }
}
