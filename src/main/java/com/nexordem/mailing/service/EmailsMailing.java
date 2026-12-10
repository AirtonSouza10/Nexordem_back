package com.nexordem.mailing.service;

import java.util.Locale;
import java.util.regex.Pattern;

/** Normalizacao e validacao de e-mails do mailing (um e-mail por unidade). */
public final class EmailsMailing {

    /** Validacao pragmatica: local@dominio.tld, sem espacos, sem dois pontos seguidos. */
    private static final Pattern VALIDO = Pattern.compile(
            "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
                    + "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*\\.[A-Za-z]{2,}$");

    private EmailsMailing() {
    }

    public static String normalizar(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean valido(String email) {
        String e = normalizar(email);
        return e.length() <= 150 && !e.contains("..") && VALIDO.matcher(e).matches();
    }
}
