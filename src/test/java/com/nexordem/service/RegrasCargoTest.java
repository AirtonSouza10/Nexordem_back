package com.nexordem.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.nexordem.enumerator.Cargo;
import com.nexordem.entidade.TipoPessoa;
import com.nexordem.exceptions.NegocioException;

class RegrasCargoTest {

    private static final TipoPessoa ADVOGADO = TipoPessoa.novo("ADVOGADO", "Advogado(a)", Cargo.MEMBRO, true);
    private static final TipoPessoa ESTUDANTE = TipoPessoa.novo("ESTUDANTE", "Estudante", Cargo.ESTUDANTE, false);
    private static final TipoPessoa OUVINTE = TipoPessoa.novo("MEMBRO_OUVINTE", "Membro ouvinte", Cargo.OUVINTE, false);
    private static final TipoPessoa CONSULTOR = TipoPessoa.novo("CONSULTOR", "Consultor", Cargo.MEMBRO, false);

    @Test
    void tipoCadastradoSemDiretoriaSoPodeSerMembro() {
        assertThatCode(() -> RegrasCargo.validar(CONSULTOR, "123", Cargo.MEMBRO)).doesNotThrowAnyException();
        assertThatThrownBy(() -> RegrasCargo.validar(CONSULTOR, "123", Cargo.PRESIDENTE))
                .hasFieldOrPropertyWithValue("codigo", "CARGO_INCOMPATIVEL")
                .hasMessageContaining("Consultor");
    }

    @ParameterizedTest
    @EnumSource(value = Cargo.class, names = { "PRESIDENTE", "VICE_PRESIDENTE", "SECRETARIO_GERAL",
            "SECRETARIO_ADJUNTO", "MEMBRO" })
    void advogadoComOabPodeSerDiretoriaOuMembro(Cargo cargo) {
        assertThatCode(() -> RegrasCargo.validar(ADVOGADO, "12345", cargo)).doesNotThrowAnyException();
    }

    @Test
    void diretoriaExigeOab() {
        assertThatThrownBy(() -> RegrasCargo.validar(ADVOGADO, null, Cargo.PRESIDENTE))
                .isInstanceOf(NegocioException.class).hasFieldOrPropertyWithValue("codigo", "OAB_OBRIGATORIA");
        assertThatThrownBy(() -> RegrasCargo.validar(ADVOGADO, " ", Cargo.MEMBRO))
                .hasFieldOrPropertyWithValue("codigo", "OAB_OBRIGATORIA");
    }

    @ParameterizedTest
    @EnumSource(value = Cargo.class, names = { "ESTUDANTE", "OUVINTE" })
    void advogadoNaoEEstudanteNemOuvinte(Cargo cargo) {
        assertThatThrownBy(() -> RegrasCargo.validar(ADVOGADO, "1", cargo))
                .hasFieldOrPropertyWithValue("codigo", "CARGO_INCOMPATIVEL");
    }

    @ParameterizedTest
    @EnumSource(value = Cargo.class, names = "ESTUDANTE", mode = EnumSource.Mode.EXCLUDE)
    void estudanteSoPodeSerEstudante(Cargo cargo) {
        assertThatThrownBy(() -> RegrasCargo.validar(ESTUDANTE, null, cargo))
                .hasFieldOrPropertyWithValue("codigo", "CARGO_INCOMPATIVEL");
        assertThatCode(() -> RegrasCargo.validar(ESTUDANTE, null, Cargo.ESTUDANTE))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(value = Cargo.class, names = "OUVINTE", mode = EnumSource.Mode.EXCLUDE)
    void ouvinteSoPodeSerOuvinte(Cargo cargo) {
        assertThatThrownBy(() -> RegrasCargo.validar(OUVINTE, "999", cargo))
                .hasFieldOrPropertyWithValue("codigo", "CARGO_INCOMPATIVEL");
        assertThatCode(() -> RegrasCargo.validar(OUVINTE, null, Cargo.OUVINTE))
                .doesNotThrowAnyException();
    }
}
