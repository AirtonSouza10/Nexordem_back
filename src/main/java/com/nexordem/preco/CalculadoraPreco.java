package com.nexordem.preco;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.nexordem.enumerator.CriterioDesconto;
import com.nexordem.enumerator.TipoDesconto;

/**
 * Motor de descontos: funcao pura, sem banco nem Spring, para ser testada a fundo.
 *
 * <h2>Regras</h2>
 * <ol>
 * <li>Valor base: o lote vigente na data (o de menor ordem entre os vigentes e com vagas); sem lote vigente,
 * o valor base do evento.</li>
 * <li>Regras aplicaveis: ativas, vigentes na data, com limite de usos disponivel e cujo criterio casa com a
 * inscricao.</li>
 * <li>Qualquer ISENCAO aplicavel: valor final 0 e {@code isento = true} (vence tudo).</li>
 * <li>Nao cumulativas: so a de maior beneficio (desconto em reais sobre o valor base). Empate: maior
 * prioridade; depois, menor id.</li>
 * <li>Cumulativas: aplicadas em sequencia, da maior para a menor prioridade, cada percentual sobre o valor que
 * restou.</li>
 * <li><b>Escolha:</b> vale o MELHOR entre (a melhor nao cumulativa) e (o conjunto das cumulativas). Elas nao se
 * somam: uma regra nao cumulativa, por definicao, nao se combina com outras. Empate: fica a nao cumulativa
 * (uma regra so e mais simples de explicar ao participante).</li>
 * <li>Cada desconto e arredondado em 2 casas (HALF_EVEN); o valor final nunca fica negativo.</li>
 * </ol>
 */
public final class CalculadoraPreco {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private CalculadoraPreco() {
    }

    // ---------------------------- entrada ----------------------------

    public record Lote(Long id, String nome, BigDecimal valor, LocalDateTime inicio, LocalDateTime fim,
            Integer quantidadeMaxima, int vendidos, int ordem) {
    }

    public record Regra(Long id, String nome, TipoDesconto tipo, BigDecimal valor, CriterioDesconto criterio,
            Long categoriaId, String codigoCupom, Long comissaoId, Integer limiteUsos, int usosRealizados,
            LocalDateTime inicio, LocalDateTime fim, boolean exigeComprovante, boolean cumulativa, int prioridade,
            boolean ativo, Set<String> cpfs) {
    }

    /**
     * @param comissoesDaPessoa comissoes (da unidade do evento) em que a pessoa e integrante aprovada
     */
    public record Participante(Long categoriaId, boolean categoriaExigeComprovante, String cpf,
            Set<Long> comissoesDaPessoa, String cupom) {
    }

    public record Contexto(boolean gratuito, BigDecimal valorBaseEvento, List<Lote> lotes, List<Regra> regras,
            Participante participante, LocalDateTime dataReferencia) {
    }

    // ---------------------------- saida ----------------------------

    public record DescontoAplicado(Long regraId, String nome, TipoDesconto tipo, BigDecimal valorRegra,
            BigDecimal valorDesconto) {
    }

    public record Resultado(BigDecimal valorBase, Long loteId, String loteNome, List<DescontoAplicado> descontos,
            BigDecimal valorDesconto, BigDecimal valorFinal, boolean isento, boolean exigeComprovante,
            boolean cupomInvalido) {
    }

    /** Sem lote vigente e sem valor base no evento (ex.: todos os lotes esgotados). */
    public static class SemPrecoException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public SemPrecoException() {
            super("Não há lote de ingresso disponível nesta data.");
        }
    }

    // ---------------------------- calculo ----------------------------

    public static Resultado calcular(Contexto c) {
        Participante p = c.participante();
        String cupom = normalizarCupom(p.cupom());
        if (c.gratuito()) {
            return new Resultado(zero(), null, null, List.of(), zero(), zero(), false, p.categoriaExigeComprovante(),
                    cupom != null);
        }

        Optional<Lote> lote = loteVigente(c.lotes(), c.dataReferencia());
        BigDecimal base;
        if (lote.isPresent()) {
            base = lote.get().valor();
        } else if (c.valorBaseEvento() != null) {
            base = c.valorBaseEvento();
        } else {
            throw new SemPrecoException();
        }
        base = arredondar(base);

        List<Regra> aplicaveis = c.regras().stream().filter(r -> aplicavel(r, p, cupom, c.dataReferencia())).toList();
        boolean cupomInvalido = cupom != null
                && aplicaveis.stream().noneMatch(r -> r.criterio() == CriterioDesconto.CUPOM);

        List<DescontoAplicado> escolhidos;
        boolean isento = false;
        Optional<Regra> isencao = aplicaveis.stream().filter(r -> r.tipo() == TipoDesconto.ISENCAO)
                .min(ordemDePreferencia());
        if (isencao.isPresent()) {
            Regra r = isencao.get();
            escolhidos = List.of(new DescontoAplicado(r.id(), r.nome(), r.tipo(), null, base));
            isento = true;
        } else {
            escolhidos = melhorCombinacao(base, aplicaveis);
        }

        BigDecimal desconto = escolhidos.stream().map(DescontoAplicado::valorDesconto).reduce(zero(), BigDecimal::add);
        if (desconto.compareTo(base) > 0) {
            desconto = base;
        }
        BigDecimal fim = base.subtract(desconto).max(zero());
        boolean exige = p.categoriaExigeComprovante() || escolhidos.stream()
                .anyMatch(d -> aplicaveis.stream().anyMatch(r -> r.id().equals(d.regraId()) && r.exigeComprovante()));
        return new Resultado(base, lote.map(Lote::id).orElse(null), lote.map(Lote::nome).orElse(null),
                List.copyOf(escolhidos), arredondar(desconto), arredondar(fim), isento, exige, cupomInvalido);
    }

    /** Melhor entre a melhor nao cumulativa e o conjunto sequencial das cumulativas. */
    private static List<DescontoAplicado> melhorCombinacao(BigDecimal base, List<Regra> aplicaveis) {
        Optional<DescontoAplicado> melhorUnica = aplicaveis.stream().filter(r -> !r.cumulativa())
                .sorted(ordemDePreferencia())
                .map(r -> new DescontoAplicado(r.id(), r.nome(), r.tipo(), r.valor(), descontoSobre(r, base)))
                .reduce((a, b) -> b.valorDesconto().compareTo(a.valorDesconto()) > 0 ? b : a);

        List<DescontoAplicado> cumulativas = new ArrayList<>();
        BigDecimal restante = base;
        for (Regra r : aplicaveis.stream().filter(Regra::cumulativa).sorted(ordemDePreferencia()).toList()) {
            BigDecimal d = descontoSobre(r, restante);
            if (d.signum() > 0) {
                cumulativas.add(new DescontoAplicado(r.id(), r.nome(), r.tipo(), r.valor(), d));
                restante = restante.subtract(d);
            }
        }
        BigDecimal totalCumulativas = base.subtract(restante);

        if (melhorUnica.isEmpty() || melhorUnica.get().valorDesconto().signum() == 0) {
            return cumulativas;
        }
        return totalCumulativas.compareTo(melhorUnica.get().valorDesconto()) > 0 ? cumulativas
                : List.of(melhorUnica.get());
    }

    /** Maior prioridade primeiro; depois menor id (regra mais antiga). */
    private static Comparator<Regra> ordemDePreferencia() {
        return Comparator.comparingInt(Regra::prioridade).reversed()
                .thenComparing(Regra::id, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    static BigDecimal descontoSobre(Regra r, BigDecimal valor) {
        BigDecimal d = switch (r.tipo()) {
            case PERCENTUAL -> valor.multiply(r.valor()).divide(CEM, 2, RoundingMode.HALF_EVEN);
            case VALOR_FIXO -> r.valor().min(valor);
            case ISENCAO -> valor;
        };
        return arredondar(d.max(zero()).min(valor));
    }

    static boolean aplicavel(Regra r, Participante p, String cupom, LocalDateTime data) {
        if (!r.ativo() || !vigente(r.inicio(), r.fim(), data)) {
            return false;
        }
        if (r.limiteUsos() != null && r.usosRealizados() >= r.limiteUsos()) {
            return false;
        }
        return switch (r.criterio()) {
            case CATEGORIA -> r.categoriaId() != null && r.categoriaId().equals(p.categoriaId());
            case CUPOM -> cupom != null && cupom.equals(normalizarCupom(r.codigoCupom()));
            case MEMBRO_COMISSAO -> p.comissoesDaPessoa() != null && (r.comissaoId() == null
                    ? !p.comissoesDaPessoa().isEmpty()
                    : p.comissoesDaPessoa().contains(r.comissaoId()));
            case LISTA_CPF -> p.cpf() != null && r.cpfs() != null && r.cpfs().contains(p.cpf());
            case PRIMEIROS_N -> true; // o N e o limite de usos, ja conferido acima
        };
    }

    public static Optional<Lote> loteVigente(List<Lote> lotes, LocalDateTime data) {
        if (lotes == null) {
            return Optional.empty();
        }
        return lotes.stream()
                .filter(l -> vigente(l.inicio(), l.fim(), data))
                .filter(l -> l.quantidadeMaxima() == null || l.vendidos() < l.quantidadeMaxima())
                .min(Comparator.comparingInt(Lote::ordem)
                        .thenComparing(Lote::inicio, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(Lote::id, Comparator.nullsLast(Comparator.naturalOrder())));
    }

    private static boolean vigente(LocalDateTime inicio, LocalDateTime fim, LocalDateTime data) {
        return (inicio == null || !data.isBefore(inicio)) && (fim == null || !data.isAfter(fim));
    }

    public static String normalizarCupom(String cupom) {
        return cupom == null || cupom.isBlank() ? null : cupom.trim().toUpperCase();
    }

    private static BigDecimal arredondar(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2);
    }
}
