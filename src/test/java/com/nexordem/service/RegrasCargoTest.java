package com.nexordem.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.TipoPessoa;
import com.nexordem.exceptions.NegocioException;

class RegrasCargoTest {

    @ParameterizedTest
    @EnumSource(value = Cargo.class, names = { "PRESIDENTE", "VICE_PRESIDENTE", "SECRETARIO_GERAL",
            "SECRETARIO_ADJUNTO", "MEMBRO" })
    void advogadoComOabPodeSerDiretoriaOuMembro(Cargo cargo) {
        assertThatCode(() -> RegrasCargo.validar(TipoPessoa.ADVOGADO, "12345", cargo)).doesNotThrowAnyException();
    }

    @Test
    void diretoriaExigeOab() {
        assertThatThrownBy(() -> RegrasCargo.validar(TipoPessoa.ADVOGADO, null, Cargo.PRESIDENTE))
                .isInstanceOf(NegocioException.class).hasFieldOrPropertyWithValue("codigo", "OAB_OBRIGATORIA");
        assertThatThrownBy(() -> RegrasCargo.validar(TipoPessoa.ADVOGADO, " ", Cargo.MEMBRO))
                .hasFieldOrPropertyWithValue("codigo", "OAB_OBRIGATORIA");
    }

    @ParameterizedTest
    @EnumSource(value = Cargo.class, names = { "ESTUDANTE", "OUVINTE" })
    void advogadoNaoEEstudanteNemOuvinte(Cargo cargo) {
        assertThatThrownBy(() -> RegrasCargo.validar(TipoPessoa.ADVOGADO, "1", cargo))
                .hasFieldOrPropertyWithValue("codigo", "CARGO_INCOMPATIVEL");
    }

    @ParameterizedTest
    @EnumSource(value = Cargo.class, names = "ESTUDANTE", mode = EnumSource.Mode.EXCLUDE)
    void estudanteSoPodeSerEstudante(Cargo cargo) {
        assertThatThrownBy(() -> RegrasCargo.validar(TipoPessoa.ESTUDANTE, null, cargo))
                .hasFieldOrPropertyWithValue("codigo", "CARGO_INCOMPATIVEL");
        assertThatCode(() -> RegrasCargo.validar(TipoPessoa.ESTUDANTE, null, Cargo.ESTUDANTE))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(value = Cargo.class, names = "OUVINTE", mode = EnumSource.Mode.EXCLUDE)
    void ouvinteSoPodeSerOuvinte(Cargo cargo) {
        assertThatThrownBy(() -> RegrasCargo.validar(TipoPessoa.MEMBRO_OUVINTE, "999", cargo))
                .hasFieldOrPropertyWithValue("codigo", "CARGO_INCOMPATIVEL");
        assertThatCode(() -> RegrasCargo.validar(TipoPessoa.MEMBRO_OUVINTE, null, Cargo.OUVINTE))
                .doesNotThrowAnyException();
    }
}
