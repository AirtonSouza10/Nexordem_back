package com.nexordem.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class LimiteRequisicoesTest {

    @Test
    void bloqueiaAcimaDoLimiteELiberaQuandoAJanelaPassa() {
        AtomicLong agora = new AtomicLong(1_000);
        LimiteRequisicoes limite = new LimiteRequisicoes(3, 60_000, agora::get);

        assertThat(limite.permitir("ip1")).isTrue();
        assertThat(limite.permitir("ip1")).isTrue();
        assertThat(limite.permitir("ip1")).isTrue();
        assertThat(limite.permitir("ip1")).isFalse();
        assertThat(limite.permitir("ip2")).as("outro IP tem seu proprio limite").isTrue();

        agora.addAndGet(59_999);
        assertThat(limite.permitir("ip1")).isFalse();
        agora.addAndGet(1);
        assertThat(limite.permitir("ip1")).as("a primeira tentativa saiu da janela").isTrue();
    }
}
