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

    /**
     * Digitos de um termo de busca que parece documento (CPF, CNPJ, OAB): so numeros e pontuacao de mascara,
     * com UF opcional na frente ("DF 12.345").
     * Termo com letras ("Maria 2") e busca por nome, entao retorna string vazia.
     */
    public static String digitosDeDocumento(String termo) {
        if (termo == null || !termo.trim().matches("(?i)([a-z]{2}[\\s/-]*)?[\\d.\\-/\\s]+")) {
            return "";
        }
        return termo.replaceAll("\\D", "");
    }
}
