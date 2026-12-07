package com.nexordem.preco;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.nexordem.enumerator.CriterioDesconto;
import com.nexordem.enumerator.TipoDesconto;
import com.nexordem.preco.CalculadoraPreco.Contexto;
import com.nexordem.preco.CalculadoraPreco.Lote;
import com.nexordem.preco.CalculadoraPreco.Participante;
import com.nexordem.preco.CalculadoraPreco.Regra;
import com.nexordem.preco.CalculadoraPreco.Resultado;

class CalculadoraPrecoTest {

    private static final LocalDateTime HOJE = LocalDateTime.of(2027, 3, 10, 12, 0);
    private static final long ESTUDANTE = 3L;
    private static final long ESTAGIARIO = 4L;
    private static final long ADVOGADO = 1L;
    private static final long COMISSAO_A = 50L;
    private static final String CPF = "52998224725";

    private long seq = 100;

    // ---------------------------- montagem ----------------------------

    private Regra regra(String nome, TipoDesconto tipo, String valor, CriterioDesconto criterio) {
        return new Regra(seq++, nome, tipo, valor == null ? null : new BigDecimal(valor), criterio, null, null, null,
                null, 0, null, null, false, false, 0, true, Set.of());
    }

    private static Regra categoria(Regra r, long categoriaId) {
        return new Regra(r.id(), r.nome(), r.tipo(), r.valor(), r.criterio(), categoriaId, r.codigoCupom(),
                r.comissaoId(), r.limiteUsos(), r.usosRealizados(), r.inicio(), r.fim(), r.exigeComprovante(),
                r.cumulativa(), r.prioridade(), r.ativo(), r.cpfs());
    }

    private static Regra cupom(Regra r, String codigo) {
        return new Regra(r.id(), r.nome(), r.tipo(), r.valor(), r.criterio(), r.categoriaId(), codigo, r.comissaoId(),
                r.limiteUsos(), r.usosRealizados(), r.inicio(), r.fim(), r.exigeComprovante(), r.cumulativa(),
                r.prioridade(), r.ativo(), r.cpfs());
    }

    private static Regra limite(Regra r, int limite, int usos) {
        return new Regra(r.id(), r.nome(), r.tipo(), r.valor(), r.criterio(), r.categoriaId(), r.codigoCupom(),
                r.comissaoId(), limite, usos, r.inicio(), r.fim(), r.exigeComprovante(), r.cumulativa(),
                r.prioridade(), r.ativo(), r.cpfs());
    }

    private static Regra cumulativa(Regra r, int prioridade) {
        return new Regra(r.id(), r.nome(), r.tipo(), r.valor(), r.criterio(), r.categoriaId(), r.codigoCupom(),
                r.comissaoId(), r.limiteUsos(), r.usosRealizados(), r.inicio(), r.fim(), r.exigeComprovante(), true,
                prioridade, r.ativo(), r.cpfs());
    }

    private static Regra prioridade(Regra r, int prioridade) {
        return new Regra(r.id(), r.nome(), r.tipo(), r.valor(), r.criterio(), r.categoriaId(), r.codigoCupom(),
                r.comissaoId(), r.limiteUsos(), r.usosRealizados(), r.inicio(), r.fim(), r.exigeComprovante(),
                r.cumulativa(), prioridade, r.ativo(), r.cpfs());
    }

    private static Regra comprovante(Regra r) {
        return new Regra(r.id(), r.nome(), r.tipo(), r.valor(), r.criterio(), r.categoriaId(), r.codigoCupom(),
                r.comissaoId(), r.limiteUsos(), r.usosRealizados(), r.inicio(), r.fim(), true, r.cumulativa(),
                r.prioridade(), r.ativo(), r.cpfs());
    }

    private static Regra vigencia(Regra r, LocalDateTime inicio, LocalDateTime fim) {
        return new Regra(r.id(), r.nome(), r.tipo(), r.valor(), r.criterio(), r.categoriaId(), r.codigoCupom(),
                r.comissaoId(), r.limiteUsos(), r.usosRealizados(), inicio, fim, r.exigeComprovante(), r.cumulativa(),
                r.prioridade(), r.ativo(), r.cpfs());
    }

    private static Regra inativa(Regra r) {
        return new Regra(r.id(), r.nome(), r.tipo(), r.valor(), r.criterio(), r.categoriaId(), r.codigoCupom(),
                r.comissaoId(), r.limiteUsos(), r.usosRealizados(), r.inicio(), r.fim(), r.exigeComprovante(),
                r.cumulativa(), r.prioridade(), false, r.cpfs());
    }

    private static Participante pessoa(long categoria, String cupom, Set<Long> comissoes) {
        return new Participante(categoria, false, CPF, comissoes, cupom);
    }

    private static Resultado calcular(String base, List<Regra> regras, Participante p) {
        return CalculadoraPreco.calcular(new Contexto(false, new BigDecimal(base), List.of(), regras, p, HOJE));
    }

    private static void valor(BigDecimal atual, String esperado) {
        assertThat(atual).isEqualByComparingTo(esperado);
        assertThat(atual.scale()).isEqualTo(2);
    }

    // ---------------------------- exemplos da especificacao ----------------------------

    @Nested
    class ExemplosDaEspecificacao {

        private final Regra estudante = comprovante(
                categoria(regra("Estudante 50%", TipoDesconto.PERCENTUAL, "50", CriterioDesconto.CATEGORIA), ESTUDANTE));
        private final Regra estagiario = categoria(
                regra("Estagiário isento", TipoDesconto.ISENCAO, null, CriterioDesconto.CATEGORIA), ESTAGIARIO);
        private final Regra membroComissao = regra("Membro de comissão 30%", TipoDesconto.PERCENTUAL, "30",
                CriterioDesconto.MEMBRO_COMISSAO);
        private final Regra oabJovem = limite(cupom(
                regra("Cupom OABJOVEM", TipoDesconto.VALOR_FIXO, "20.00", CriterioDesconto.CUPOM), "OABJOVEM"), 100, 0);
        private final Regra primeiros50 = limite(
                regra("Primeiros 50", TipoDesconto.PERCENTUAL, "20", CriterioDesconto.PRIMEIROS_N), 50, 0);

        @Test
        void estudanteTem50PorCentoEExigeComprovante() {
            Resultado r = calcular("200.00", List.of(estudante), pessoa(ESTUDANTE, null, Set.of()));
            valor(r.valorBase(), "200.00");
            valor(r.valorDesconto(), "100.00");
            valor(r.valorFinal(), "100.00");
            assertThat(r.exigeComprovante()).isTrue();
            assertThat(r.isento()).isFalse();
            assertThat(r.descontos()).extracting(d -> d.nome()).containsExactly("Estudante 50%");
        }

        @Test
        void estagiarioEIsento() {
            Resultado r = calcular("200.00", List.of(estudante, estagiario, membroComissao),
                    pessoa(ESTAGIARIO, null, Set.of(COMISSAO_A)));
            assertThat(r.isento()).isTrue();
            valor(r.valorFinal(), "0.00");
            valor(r.valorDesconto(), "200.00");
            assertThat(r.descontos()).extracting(d -> d.nome()).containsExactly("Estagiário isento");
        }

        @Test
        void membroDeQualquerComissaoDaUnidadeTem30PorCento() {
            Resultado r = calcular("150.00", List.of(membroComissao), pessoa(ADVOGADO, null, Set.of(COMISSAO_A)));
            valor(r.valorFinal(), "105.00");
            Resultado semComissao = calcular("150.00", List.of(membroComissao), pessoa(ADVOGADO, null, Set.of()));
            valor(semComissao.valorFinal(), "150.00");
            assertThat(semComissao.descontos()).isEmpty();
        }

        @Test
        void cupomOabJovemDaVinteReaisAteCemUsos() {
            Resultado r = calcular("120.00", List.of(oabJovem), pessoa(ADVOGADO, "oabjovem", Set.of()));
            valor(r.valorFinal(), "100.00");
            assertThat(r.cupomInvalido()).isFalse();

            Regra esgotado = limite(oabJovem, 100, 100);
            Resultado r2 = calcular("120.00", List.of(esgotado), pessoa(ADVOGADO, "OABJOVEM", Set.of()));
            valor(r2.valorFinal(), "120.00");
            assertThat(r2.cupomInvalido()).isTrue();
        }

        @Test
        void primeirosCinquentaInscritosTem20PorCento() {
            valor(calcular("100.00", List.of(limite(primeiros50, 50, 49)), pessoa(ADVOGADO, null, Set.of()))
                    .valorFinal(), "80.00");
            valor(calcular("100.00", List.of(limite(primeiros50, 50, 50)), pessoa(ADVOGADO, null, Set.of()))
                    .valorFinal(), "100.00");
        }

        @Test
        void estudanteECupomNaoCumulativosValeOMaior() {
            // 50% de R$ 30 = R$ 15 < cupom de R$ 20
            Resultado barato = calcular("30.00", List.of(estudante, oabJovem), pessoa(ESTUDANTE, "OABJOVEM", Set.of()));
            valor(barato.valorFinal(), "10.00");
            assertThat(barato.descontos()).extracting(d -> d.nome()).containsExactly("Cupom OABJOVEM");
            assertThat(barato.exigeComprovante()).isFalse();
            // 50% de R$ 200 = R$ 100 > cupom de R$ 20
            Resultado caro = calcular("200.00", List.of(estudante, oabJovem), pessoa(ESTUDANTE, "OABJOVEM", Set.of()));
            valor(caro.valorFinal(), "100.00");
            assertThat(caro.descontos()).extracting(d -> d.nome()).containsExactly("Estudante 50%");
        }
    }

    // ---------------------------- combinacao ----------------------------

    @Nested
    class Combinacao {

        @Test
        void cumulativasAplicamEmSequenciaPorPrioridade() {
            Regra dezPorCento = cumulativa(regra("10%", TipoDesconto.PERCENTUAL, "10", CriterioDesconto.PRIMEIROS_N), 5);
            dezPorCento = limite(dezPorCento, 10, 0);
            Regra vinteReais = cumulativa(
                    cupom(regra("R$ 20", TipoDesconto.VALOR_FIXO, "20", CriterioDesconto.CUPOM), "X"), 1);
            // prioridade 5 primeiro: 100 - 10% = 90; depois -20 = 70
            Resultado r = calcular("100.00", List.of(vinteReais, dezPorCento), pessoa(ADVOGADO, "x", Set.of()));
            valor(r.valorFinal(), "70.00");
            assertThat(r.descontos()).extracting(d -> d.nome()).containsExactly("10%", "R$ 20");

            // invertendo a prioridade: 100 - 20 = 80; depois -10% = 72
            Resultado r2 = calcular("100.00", List.of(prioridade(vinteReais, 9), dezPorCento),
                    pessoa(ADVOGADO, "x", Set.of()));
            valor(r2.valorFinal(), "72.00");
        }

        @Test
        void naoCumulativaECumulativasNaoSeSomamValeOMelhorConjunto() {
            Regra trinta = categoria(regra("30%", TipoDesconto.PERCENTUAL, "30", CriterioDesconto.CATEGORIA), ADVOGADO);
            Regra c1 = cumulativa(cupom(regra("C1 20%", TipoDesconto.PERCENTUAL, "20", CriterioDesconto.CUPOM), "C1"), 1);
            Regra c2 = cumulativa(regra("C2 10%", TipoDesconto.PERCENTUAL, "10", CriterioDesconto.MEMBRO_COMISSAO), 0);
            // cumulativas: 100 -> 80 -> 72 (28 de desconto) < 30 da nao cumulativa
            Resultado r = calcular("100.00", List.of(trinta, c1, c2), pessoa(ADVOGADO, "C1", Set.of(COMISSAO_A)));
            valor(r.valorFinal(), "70.00");
            assertThat(r.descontos()).hasSize(1);
            // com 25%, a nao cumulativa perde para as cumulativas (28)
            Regra vinteECinco = categoria(regra("25%", TipoDesconto.PERCENTUAL, "25", CriterioDesconto.CATEGORIA),
                    ADVOGADO);
            Resultado r2 = calcular("100.00", List.of(vinteECinco, c1, c2), pessoa(ADVOGADO, "C1", Set.of(COMISSAO_A)));
            valor(r2.valorFinal(), "72.00");
            assertThat(r2.descontos()).extracting(d -> d.nome()).containsExactly("C1 20%", "C2 10%");
        }

        @Test
        void empateEntreNaoCumulativasFicaAMaiorPrioridade() {
            Regra a = categoria(regra("A", TipoDesconto.VALOR_FIXO, "10", CriterioDesconto.CATEGORIA), ADVOGADO);
            Regra b = prioridade(limite(regra("B", TipoDesconto.PERCENTUAL, "10", CriterioDesconto.PRIMEIROS_N), 5, 0), 3);
            Resultado r = calcular("100.00", List.of(a, b), pessoa(ADVOGADO, null, Set.of()));
            assertThat(r.descontos()).extracting(d -> d.nome()).containsExactly("B");
        }

        @Test
        void empateEntreNaoCumulativaECumulativasFicaANaoCumulativa() {
            Regra unica = categoria(regra("Única 20", TipoDesconto.VALOR_FIXO, "20", CriterioDesconto.CATEGORIA), ADVOGADO);
            Regra cum = cumulativa(cupom(regra("Cum 20", TipoDesconto.VALOR_FIXO, "20", CriterioDesconto.CUPOM), "Z"), 0);
            Resultado r = calcular("100.00", List.of(unica, cum), pessoa(ADVOGADO, "Z", Set.of()));
            assertThat(r.descontos()).extracting(d -> d.nome()).containsExactly("Única 20");
        }

        @Test
        void isencaoVenceCumulativasENaoCumulativas() {
            Regra isencao = regra("Lista VIP", TipoDesconto.ISENCAO, null, CriterioDesconto.LISTA_CPF);
            isencao = new Regra(isencao.id(), isencao.nome(), isencao.tipo(), null, isencao.criterio(), null, null, null,
                    null, 0, null, null, false, true, 0, true, Set.of(CPF));
            Regra cinquenta = categoria(regra("50%", TipoDesconto.PERCENTUAL, "50", CriterioDesconto.CATEGORIA), ADVOGADO);
            Resultado r = calcular("80.00", List.of(cinquenta, isencao), pessoa(ADVOGADO, null, Set.of()));
            assertThat(r.isento()).isTrue();
            valor(r.valorFinal(), "0.00");
        }
    }

    // ---------------------------- limites e bordas ----------------------------

    @Nested
    class Bordas {

        @Test
        void valorFinalNuncaNegativo() {
            Regra grande = cupom(regra("R$ 500", TipoDesconto.VALOR_FIXO, "500", CriterioDesconto.CUPOM), "GRANDE");
            Resultado r = calcular("49.90", List.of(grande), pessoa(ADVOGADO, "GRANDE", Set.of()));
            valor(r.valorFinal(), "0.00");
            valor(r.valorDesconto(), "49.90");
            assertThat(r.isento()).isFalse();
        }

        @Test
        void arredondaMeiaParaOPar() {
            // 33,3% de 10,05 = 3,34665 -> 3,35; 12,5% de 0,10 = 0,0125 -> 0,01 (HALF_EVEN)
            Regra r1 = categoria(regra("33,3%", TipoDesconto.PERCENTUAL, "33.3", CriterioDesconto.CATEGORIA), ADVOGADO);
            valor(calcular("10.05", List.of(r1), pessoa(ADVOGADO, null, Set.of())).valorDesconto(), "3.35");
            Regra r2 = categoria(regra("12,5%", TipoDesconto.PERCENTUAL, "12.5", CriterioDesconto.CATEGORIA), ADVOGADO);
            valor(calcular("0.10", List.of(r2), pessoa(ADVOGADO, null, Set.of())).valorDesconto(), "0.01");
            // 2,5% de 1,00 = 0,025 -> 0,02 (par)
            Regra r3 = categoria(regra("2,5%", TipoDesconto.PERCENTUAL, "2.5", CriterioDesconto.CATEGORIA), ADVOGADO);
            valor(calcular("1.00", List.of(r3), pessoa(ADVOGADO, null, Set.of())).valorDesconto(), "0.02");
        }

        @Test
        void ignoraInativasForaDaVigenciaEOutraCategoria() {
            Regra base = categoria(regra("50%", TipoDesconto.PERCENTUAL, "50", CriterioDesconto.CATEGORIA), ADVOGADO);
            List<Regra> regras = List.of(inativa(base),
                    vigencia(base, HOJE.plusDays(1), null),
                    vigencia(base, null, HOJE.minusSeconds(1)),
                    categoria(base, ESTUDANTE));
            Resultado r = calcular("100.00", regras, pessoa(ADVOGADO, null, Set.of()));
            valor(r.valorFinal(), "100.00");
            assertThat(r.descontos()).isEmpty();
            // vigencia inclusiva nas pontas
            valor(calcular("100.00", List.of(vigencia(base, HOJE, HOJE)), pessoa(ADVOGADO, null, Set.of())).valorFinal(),
                    "50.00");
        }

        @Test
        void comissaoEspecifica() {
            Regra r = regra("Comissão A", TipoDesconto.PERCENTUAL, "10", CriterioDesconto.MEMBRO_COMISSAO);
            r = new Regra(r.id(), r.nome(), r.tipo(), r.valor(), r.criterio(), null, null, COMISSAO_A, null, 0, null, null,
                    false, false, 0, true, Set.of());
            valor(calcular("100.00", List.of(r), pessoa(ADVOGADO, null, Set.of(COMISSAO_A))).valorFinal(), "90.00");
            valor(calcular("100.00", List.of(r), pessoa(ADVOGADO, null, Set.of(99L))).valorFinal(), "100.00");
        }

        @Test
        void cupomDesconhecidoEMarcadoComoInvalido() {
            Resultado r = calcular("100.00", List.of(), pessoa(ADVOGADO, "NAOEXISTE", Set.of()));
            assertThat(r.cupomInvalido()).isTrue();
            assertThat(calcular("100.00", List.of(), pessoa(ADVOGADO, "  ", Set.of())).cupomInvalido()).isFalse();
        }

        @Test
        void categoriaQueExigeComprovanteMarcaOResultado() {
            Participante p = new Participante(ESTUDANTE, true, CPF, Set.of(), null);
            assertThat(calcular("100.00", List.of(), p).exigeComprovante()).isTrue();
        }

        @Test
        void eventoGratuitoNaoTemValor() {
            Resultado r = CalculadoraPreco.calcular(new Contexto(true, null, List.of(), List.of(),
                    pessoa(ADVOGADO, null, Set.of()), HOJE));
            valor(r.valorFinal(), "0.00");
            assertThat(r.isento()).isFalse();
        }
    }

    // ---------------------------- lotes ----------------------------

    @Nested
    class Lotes {

        private Lote lote(long id, String valor, LocalDateTime inicio, LocalDateTime fim, Integer max, int vendidos,
                int ordem) {
            return new Lote(id, "Lote " + id, new BigDecimal(valor), inicio, fim, max, vendidos, ordem);
        }

        private Resultado comLotes(List<Lote> lotes, String valorEvento, List<Regra> regras) {
            return CalculadoraPreco.calcular(new Contexto(false, valorEvento == null ? null : new BigDecimal(valorEvento),
                    lotes, regras, pessoa(ESTUDANTE, null, Set.of()), HOJE));
        }

        @Test
        void usaOLoteVigenteNaData() {
            List<Lote> lotes = List.of(
                    lote(1, "80.00", HOJE.minusDays(30), HOJE.minusDays(1), null, 0, 1),
                    lote(2, "100.00", HOJE.minusDays(1), HOJE.plusDays(10), null, 0, 2),
                    lote(3, "120.00", HOJE.plusDays(10), null, null, 0, 3));
            Resultado r = comLotes(lotes, "150.00", List.of());
            valor(r.valorBase(), "100.00");
            assertThat(r.loteId()).isEqualTo(2L);
        }

        @Test
        void loteEsgotadoPassaParaOProximoVigente() {
            List<Lote> lotes = new ArrayList<>(List.of(
                    lote(1, "80.00", null, null, 10, 10, 1),
                    lote(2, "100.00", null, null, null, 0, 2)));
            valor(comLotes(lotes, null, List.of()).valorBase(), "100.00");
        }

        @Test
        void semLoteVigenteUsaOValorDoEventoOuFalha() {
            List<Lote> encerrados = List.of(lote(1, "80.00", null, HOJE.minusDays(1), null, 0, 1));
            valor(comLotes(encerrados, "150.00", List.of()).valorBase(), "150.00");
            assertThatThrownBy(() -> comLotes(encerrados, null, List.of()))
                    .isInstanceOf(CalculadoraPreco.SemPrecoException.class);
        }

        @Test
        void descontoIncideSobreOLote() {
            Regra estudante = categoria(regra("50%", TipoDesconto.PERCENTUAL, "50", CriterioDesconto.CATEGORIA), ESTUDANTE);
            Resultado r = comLotes(List.of(lote(1, "90.00", null, null, null, 0, 1)), "200.00", List.of(estudante));
            valor(r.valorFinal(), "45.00");
        }
    }
}
