package com.nexordem.variaveis;

import java.time.LocalDate;

/**
 * Data por extenso no estilo de ata: 10/12/2026 = "Aos dez dias do mês de dezembro do ano de dois mil e vinte e seis";
 * 01/03/2027 = "Ao primeiro dia do mês de março do ano de dois mil e vinte e sete". Funcao pura.
 */
public final class DataEmAta {

    private static final String[] UNIDADES = { "zero", "um", "dois", "três", "quatro", "cinco", "seis", "sete",
            "oito", "nove", "dez", "onze", "doze", "treze", "quatorze", "quinze", "dezesseis", "dezessete", "dezoito",
            "dezenove" };
    private static final String[] DEZENAS = { "", "", "vinte", "trinta", "quarenta", "cinquenta", "sessenta",
            "setenta", "oitenta", "noventa" };
    private static final String[] CENTENAS = { "", "cento", "duzentos", "trezentos", "quatrocentos", "quinhentos",
            "seiscentos", "setecentos", "oitocentos", "novecentos" };
    private static final String[] MESES = { "janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho",
            "agosto", "setembro", "outubro", "novembro", "dezembro" };

    private DataEmAta() {
    }

    public static String formatar(LocalDate d) {
        String dia = d.getDayOfMonth() == 1 ? "Ao primeiro dia"
                : "Aos " + numero(d.getDayOfMonth()) + " dias";
        return dia + " do mês de " + MESES[d.getMonthValue() - 1] + " do ano de " + numero(d.getYear());
    }

    /** Numero cardinal por extenso, de 0 a 9999 ("dois mil e vinte e seis"). */
    static String numero(int n) {
        if (n < 0 || n > 9999) {
            throw new IllegalArgumentException("Fora do intervalo: " + n);
        }
        if (n < 1000) {
            return ate999(n);
        }
        int milhar = n / 1000;
        int resto = n % 1000;
        String m = milhar == 1 ? "mil" : UNIDADES[milhar] + " mil";
        if (resto == 0) {
            return m;
        }
        // "e" depois do mil quando o resto e ate 100 ou uma centena redonda
        boolean comE = resto <= 100 || resto % 100 == 0;
        return m + (comE ? " e " : " ") + ate999(resto);
    }

    private static String ate999(int n) {
        if (n < 20) {
            return UNIDADES[n];
        }
        if (n < 100) {
            return DEZENAS[n / 10] + (n % 10 == 0 ? "" : " e " + UNIDADES[n % 10]);
        }
        if (n == 100) {
            return "cem";
        }
        int resto = n % 100;
        return CENTENAS[n / 100] + (resto == 0 ? "" : " e " + ate999(resto));
    }
}
