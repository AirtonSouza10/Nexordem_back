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

    @Test
    void digitosDeDocumentoSoQuandoOTermoPareceDocumento() {
        assertThat(TextoUtils.digitosDeDocumento("123.456.789-09")).isEqualTo("12345678909");
        assertThat(TextoUtils.digitosDeDocumento(" 12.345.678/0001-90 ")).isEqualTo("12345678000190");
        assertThat(TextoUtils.digitosDeDocumento("DF 12.345")).isEqualTo("12345");
        assertThat(TextoUtils.digitosDeDocumento("123")).isEqualTo("123");
        // nome com numero e busca por nome: nao pode casar CPF de outras pessoas
        assertThat(TextoUtils.digitosDeDocumento("Pessoa Export 3f2a91")).isEmpty();
        assertThat(TextoUtils.digitosDeDocumento("Maria 2")).isEmpty();
        assertThat(TextoUtils.digitosDeDocumento("")).isEmpty();
        assertThat(TextoUtils.digitosDeDocumento(null)).isEmpty();
    }
}
