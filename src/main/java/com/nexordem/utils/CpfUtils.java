package com.nexordem.utils;

/** Validacao, normalizacao e mascara de CPF. */
public final class CpfUtils {

    private CpfUtils() {
    }

    /** Remove tudo que nao for digito; retorna null para vazio. */
    public static String normalizar(String cpf) {
        if (cpf == null) {
            return null;
        }
        String digitos = cpf.replaceAll("\\D", "");
        return digitos.isEmpty() ? null : digitos;
    }

    /** Valida os digitos verificadores (aceita com ou sem mascara). */
    public static boolean isValido(String cpf) {
        String d = normalizar(cpf);
        if (d == null || d.length() != 11 || d.chars().distinct().count() == 1) {
            return false;
        }
        return digito(d, 9) == d.charAt(9) - '0' && digito(d, 10) == d.charAt(10) - '0';
    }

    private static int digito(String d, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += (d.charAt(i) - '0') * (tamanho + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    /** 12345678909 -> 123.456.789-09 */
    public static String formatar(String cpf) {
        String d = normalizar(cpf);
        if (d == null || d.length() != 11) {
            return cpf;
        }
        return d.substring(0, 3) + "." + d.substring(3, 6) + "." + d.substring(6, 9) + "-" + d.substring(9);
    }

    /** 12345678909 -> ***.456.789-** (LGPD: usado nas listagens). */
    public static String mascarar(String cpf) {
        String d = normalizar(cpf);
        if (d == null || d.length() != 11) {
            return null;
        }
        return "***." + d.substring(3, 6) + "." + d.substring(6, 9) + "-**";
    }
}
