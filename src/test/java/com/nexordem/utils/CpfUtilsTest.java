package com.nexordem.utils;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

public class CpfUtilsTest {

    @Test
    void validaDigitosVerificadoresComESemMascara() {
        assertThat(CpfUtils.isValido("529.982.247-25")).isTrue();
        assertThat(CpfUtils.isValido("52998224725")).isTrue();
        assertThat(CpfUtils.isValido("529.982.247-24")).isFalse();
        assertThat(CpfUtils.isValido("111.111.111-11")).isFalse();
        assertThat(CpfUtils.isValido("123")).isFalse();
        assertThat(CpfUtils.isValido(null)).isFalse();
    }

    @Test
    void normalizaFormataEMascara() {
        assertThat(CpfUtils.normalizar(" 529.982.247-25 ")).isEqualTo("52998224725");
        assertThat(CpfUtils.normalizar("  ")).isNull();
        assertThat(CpfUtils.formatar("52998224725")).isEqualTo("529.982.247-25");
        assertThat(CpfUtils.mascarar("52998224725")).isEqualTo("***.982.247-**");
    }

    /** Gera um CPF valido a partir de 9 digitos (usado nos testes de integracao). */
    public static String gerar(long base) {
        String b = String.format("%09d", Math.abs(base) % 1_000_000_000L);
        for (int dv = 0; dv < 100; dv++) {
            String candidato = b + String.format("%02d", dv);
            if (CpfUtils.isValido(candidato)) {
                return candidato;
            }
        }
        throw new IllegalStateException();
    }
}
