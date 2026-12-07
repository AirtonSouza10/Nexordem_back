package com.nexordem.utils;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextoUtilsTest {

    @Test
    void normalizaAcentosEspacosEMaiusculas() {
        assertThat(TextoUtils.normalizar("  Família   e Sucessões ")).isEqualTo("familia e sucessoes");
    }

    @Test
    void extraiSomenteDigitos() {
        assertThat(TextoUtils.somenteDigitos("123.456.789-09")).isEqualTo("12345678909");
    }
}
