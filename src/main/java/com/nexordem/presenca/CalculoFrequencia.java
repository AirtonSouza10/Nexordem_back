package com.nexordem.presenca;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Frequencia do participante = carga horaria das sessoes em que esteve presente / carga horaria de todas as sessoes.
 * <ul>
 * <li>Evento sem sessoes: 100% se tem presenca no evento todo, senao 0%.</li>
 * <li>Sessoes todas sem carga horaria: conta cada sessao com o mesmo peso.</li>
 * </ul>
 * O denominador e a soma das sessoes (e nao a carga total manual do evento), para que 100% seja sempre alcancavel.
 */
public final class CalculoFrequencia {

    private CalculoFrequencia() {
    }

    /**
     * @param cargaPorSessao carga horaria (minutos) de cada sessao do evento
     * @param presentes      ids das sessoes com presenca (pode conter null = evento todo)
     * @return percentual de 0 a 100, arredondado para baixo
     */
    public static int percentual(Map<Long, Integer> cargaPorSessao, Collection<Long> presentes) {
        if (cargaPorSessao.isEmpty()) {
            return presentes.stream().anyMatch(Objects::isNull) ? 100 : 0;
        }
        Set<Long> sessoes = cargaPorSessao.keySet();
        long total = cargaPorSessao.values().stream().mapToLong(Integer::longValue).sum();
        if (total <= 0) {
            long presentesValidos = presentes.stream().filter(s -> s != null && sessoes.contains(s)).distinct()
                    .count();
            return (int) (presentesValidos * 100 / sessoes.size());
        }
        long cumprida = presentes.stream().filter(s -> s != null && sessoes.contains(s)).distinct()
                .mapToLong(s -> cargaPorSessao.get(s)).sum();
        return (int) (cumprida * 100 / total);
    }

    /** Minutos cumpridos (soma das sessoes presentes). Sem sessoes, devolve a carga do evento se presente. */
    public static int minutosCumpridos(Map<Long, Integer> cargaPorSessao, Collection<Long> presentes,
            int cargaEvento) {
        if (cargaPorSessao.isEmpty()) {
            return presentes.stream().anyMatch(Objects::isNull) ? cargaEvento : 0;
        }
        return presentes.stream().filter(s -> s != null && cargaPorSessao.containsKey(s)).distinct()
                .mapToInt(cargaPorSessao::get).sum();
    }
}
