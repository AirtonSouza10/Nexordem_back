package com.nexordem.mailing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.nexordem.exceptions.NegocioException;
import com.nexordem.mailing.service.ContatoService;
import com.nexordem.mailing.service.EmailsMailing;

class ContatosRegrasTest {

    @Test
    void normalizaEValidaEmail() {
        assertThat(EmailsMailing.normalizar("  Ana.Silva@Exemplo.COM.br ")).isEqualTo("ana.silva@exemplo.com.br");
        assertThat(EmailsMailing.valido("ana+news@exemplo.com.br")).isTrue();
        assertThat(EmailsMailing.valido(" ANA@EXEMPLO.COM ")).isTrue();
        for (String ruim : List.of("", "ana", "ana@", "@x.com", "ana@x", "ana x@y.com", "ana..b@x.com", "ana@x..com",
                "ana@-x.com")) {
            assertThat(EmailsMailing.valido(ruim)).as(ruim).isFalse();
        }
    }

    @Test
    void chaveDeCampoExtraAPartirDaColuna() {
        assertThat(ContatoService.chaveExtra("Área de atuação")).isEqualTo("areaDeAtuacao");
        assertThat(ContatoService.chaveExtra("Nº OAB")).isEqualTo("nOab");
        assertThat(ContatoService.chaveExtra("2024")).isEqualTo("campo2024");
        assertThat(ContatoService.chaveExtra("Nome")).isEqualTo("nomeExtra");
    }

    @Test
    void camposExtrasValidados() {
        assertThat(ContatoService.validarExtras(Map.of("areaDeAtuacao", " Família "))).containsEntry("areaDeAtuacao",
                "Família");
        assertThatThrownBy(() -> ContatoService.validarExtras(Map.of("email", "x"))).isInstanceOf(NegocioException.class);
        assertThatThrownBy(() -> ContatoService.validarExtras(Map.of("com espaco", "x")))
                .isInstanceOf(NegocioException.class);
    }
}
