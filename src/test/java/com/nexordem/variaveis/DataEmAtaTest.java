package com.nexordem.variaveis;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Data por extenso no estilo de ata (termo de posse) e a formatacao "extenso". */
class DataEmAtaTest {

    /** Dias 1 a 31 por extenso, escritos a mao (nao derivados do codigo testado). */
    private static final String[] DIAS = { null, "primeiro", "dois", "três", "quatro", "cinco", "seis", "sete",
            "oito", "nove", "dez", "onze", "doze", "treze", "quatorze", "quinze", "dezesseis", "dezessete", "dezoito",
            "dezenove", "vinte", "vinte e um", "vinte e dois", "vinte e três", "vinte e quatro", "vinte e cinco",
            "vinte e seis", "vinte e sete", "vinte e oito", "vinte e nove", "trinta", "trinta e um" };
    private static final String[] MESES = { "janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho",
            "agosto", "setembro", "outubro", "novembro", "dezembro" };
    private static final String[] UNIDADES = { "", "um", "dois", "três", "quatro", "cinco", "seis", "sete", "oito",
            "nove" };
    private static final String[] DEZ_A_DEZENOVE = { "dez", "onze", "doze", "treze", "quatorze", "quinze",
            "dezesseis", "dezessete", "dezoito", "dezenove" };
    private static final String[] DEZENAS = { "", "", "vinte", "trinta", "quarenta", "cinquenta", "sessenta",
            "setenta", "oitenta", "noventa" };

    @Test
    void exemplosDoDocumento() {
        assertThat(DataEmAta.formatar(LocalDate.of(2026, 12, 10)))
                .isEqualTo("Aos dez dias do mês de dezembro do ano de dois mil e vinte e seis");
        assertThat(DataEmAta.formatar(LocalDate.of(2027, 3, 1)))
                .isEqualTo("Ao primeiro dia do mês de março do ano de dois mil e vinte e sete");
        assertThat(DataEmAta.formatar(LocalDate.of(2026, 4, 21)))
                .isEqualTo("Aos vinte e um dias do mês de abril do ano de dois mil e vinte e seis");
        assertThat(DataEmAta.formatar(LocalDate.of(2000, 1, 31)))
                .isEqualTo("Aos trinta e um dias do mês de janeiro do ano de dois mil");
    }

    @Test
    void todosOsDiasMesesEAnosDe2000a2099() {
        for (int ano = 2000; ano <= 2099; ano++) {
            for (int mes = 1; mes <= 12; mes++) {
                int ultimo = LocalDate.of(ano, mes, 1).lengthOfMonth();
                for (int dia = 1; dia <= ultimo; dia++) {
                    String esperado = (dia == 1 ? "Ao primeiro dia" : "Aos " + DIAS[dia] + " dias") + " do mês de "
                            + MESES[mes - 1] + " do ano de " + ano(ano);
                    assertThat(DataEmAta.formatar(LocalDate.of(ano, mes, dia))).as(ano + "-" + mes + "-" + dia)
                            .isEqualTo(esperado);
                }
            }
        }
    }

    @Test
    void numerosComCentenasEMilhares() {
        Map<Integer, String> casos = Map.of(100, "cem", 101, "cento e um", 1999, "mil novecentos e noventa e nove",
                2100, "dois mil e cem", 2150, "dois mil cento e cinquenta", 1000, "mil", 2000, "dois mil");
        casos.forEach((n, t) -> assertThat(DataEmAta.numero(n)).as(String.valueOf(n)).isEqualTo(t));
    }

    @Test
    void formatacaoExtensoUsaOValorDeOrigemDaData() {
        var filtros = List.of(new Formatadores.Filtro(Formatadores.EXTENSO_ATA, null));
        assertThat(Formatadores.aplicar("10 de dezembro de 2026", "2026-12-10", filtros))
                .isEqualTo("Aos dez dias do mês de dezembro do ano de dois mil e vinte e seis");
        assertThat(Formatadores.aplicar("10 de dezembro de 2026", "2026-12-10T19:00", filtros))
                .as("data e hora").startsWith("Aos dez dias");
        assertThat(Formatadores.aplicar("1 de março de 2027", null, filtros)).as("sem bruto, le o texto")
                .isEqualTo("Ao primeiro dia do mês de março do ano de dois mil e vinte e sete");
        assertThat(Formatadores.aplicar("Comissão", null, filtros)).as("não é data: fica igual")
                .isEqualTo("Comissão");
        assertThat(Formatadores.problema(new Formatadores.Filtro("extenso", null))).isNull();
        assertThat(Formatadores.problema(new Formatadores.Filtro("extenso", "x"))).contains("não recebe valor");
    }

    private static String ano(int ano) {
        int r = ano - 2000;
        if (r == 0) {
            return "dois mil";
        }
        String resto;
        if (r < 10) {
            resto = UNIDADES[r];
        } else if (r < 20) {
            resto = DEZ_A_DEZENOVE[r - 10];
        } else {
            resto = DEZENAS[r / 10] + (r % 10 == 0 ? "" : " e " + UNIDADES[r % 10]);
        }
        return "dois mil e " + resto;
    }
}
