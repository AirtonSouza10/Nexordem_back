package com.nexordem.presenca;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class CalculoFrequenciaTest {

    private static Map<Long, Integer> sessoes(int... cargas) {
        Map<Long, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < cargas.length; i++) {
            m.put((long) i + 1, cargas[i]);
        }
        return m;
    }

    @Test
    void proporcionalACargaHorariaDasSessoesPresentes() {
        Map<Long, Integer> s = sessoes(120, 60, 60, 60); // 5 horas
        assertThat(CalculoFrequencia.percentual(s, List.of())).isZero();
        assertThat(CalculoFrequencia.percentual(s, List.of(1L))).isEqualTo(40);
        assertThat(CalculoFrequencia.percentual(s, List.of(1L, 2L, 3L))).isEqualTo(80);
        assertThat(CalculoFrequencia.percentual(s, List.of(1L, 2L, 3L, 4L))).isEqualTo(100);
        assertThat(CalculoFrequencia.minutosCumpridos(s, List.of(1L, 3L), 0)).isEqualTo(180);
    }

    @Test
    void arredondaParaBaixoParaNaoPassarDoMinimoPorArredondamento() {
        // 2h de 3h = 66,6% -> 66 (abaixo de 67)
        assertThat(CalculoFrequencia.percentual(sessoes(120, 60), List.of(1L))).isEqualTo(66);
    }

    @Test
    void ignoraRepeticoesESessoesDeOutroEvento() {
        Map<Long, Integer> s = sessoes(60, 60);
        assertThat(CalculoFrequencia.percentual(s, List.of(1L, 1L, 99L))).isEqualTo(50);
    }

    @Test
    void eventoSemSessoesValeAPresencaNoEventoTodo() {
        assertThat(CalculoFrequencia.percentual(Map.of(), Arrays.asList((Long) null))).isEqualTo(100);
        assertThat(CalculoFrequencia.percentual(Map.of(), List.of())).isZero();
        assertThat(CalculoFrequencia.minutosCumpridos(Map.of(), Arrays.asList((Long) null), 480)).isEqualTo(480);
    }

    @Test
    void sessoesSemCargaContamPorQuantidade() {
        assertThat(CalculoFrequencia.percentual(sessoes(0, 0, 0, 0), List.of(1L, 2L, 4L))).isEqualTo(75);
    }
}
