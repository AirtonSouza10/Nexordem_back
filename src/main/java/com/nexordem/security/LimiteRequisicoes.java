package com.nexordem.security;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Limite simples por chave (ex.: IP) em janela deslizante, guardado em memoria.
 * Suficiente para uma instancia; com varias instancias, trocar por um limite no proxy/gateway.
 */
public class LimiteRequisicoes {

    private final int limite;
    private final long janelaMillis;
    private final LongSupplier relogio;
    private final Map<String, Deque<Long>> acessos = new ConcurrentHashMap<>();

    public LimiteRequisicoes(int limite, long janelaMillis, LongSupplier relogio) {
        this.limite = limite;
        this.janelaMillis = janelaMillis;
        this.relogio = relogio;
    }

    /** Registra a tentativa e diz se ela esta dentro do limite. */
    public boolean permitir(String chave) {
        long agora = relogio.getAsLong();
        if (acessos.size() > 10_000) {
            limpar(agora);
        }
        Deque<Long> fila = acessos.computeIfAbsent(chave, k -> new ArrayDeque<>());
        synchronized (fila) {
            while (!fila.isEmpty() && agora - fila.peekFirst() >= janelaMillis) {
                fila.pollFirst();
            }
            if (fila.size() >= limite) {
                return false;
            }
            fila.addLast(agora);
            return true;
        }
    }

    private void limpar(long agora) {
        acessos.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                return e.getValue().isEmpty() || agora - e.getValue().peekLast() >= janelaMillis;
            }
        });
    }
}
