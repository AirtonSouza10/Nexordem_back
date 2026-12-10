package com.nexordem.mailing.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.nexordem.mailing.entidade.CategoriaContato;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.enumerator.StatusContato;
import com.nexordem.mailing.service.DestinatariosCampanha.Motivo;

class DestinatariosCampanhaTest {

    @Test
    void foraDaListaDescadastradoBounceInvalidoSupressaoERepetido() {
        CategoriaContato prev = categoria(1L, "Previdenciário");
        CategoriaContato trab = categoria(2L, "Trabalhista");
        List<Contato> lista = List.of(
                contato(prev, "Ana Lima", "ana@x.com", StatusContato.ATIVO),
                contato(prev, "Bia", "bia@x.com", StatusContato.DESCADASTRADO),
                contato(trab, "Caio", "caio@x.com", StatusContato.BOUNCE),
                contato(trab, "Davi", "davi@x", StatusContato.ATIVO),
                contato(trab, "Eva", "eva@x.com", StatusContato.INVALIDO),
                contato(trab, "Fabi", "fabi@x.com", StatusContato.ATIVO),
                contato(trab, "Ana de novo", "ANA@x.com ", StatusContato.ATIVO),
                contato(trab, "Gil", "gil@x.com", StatusContato.ATIVO));

        var alvos = DestinatariosCampanha.classificar(lista, Set.of("fabi@x.com"));

        assertThat(alvos).extracting(DestinatariosCampanha.Alvo::motivo).containsExactly(null, Motivo.DESCADASTRADO,
                Motivo.BOUNCE, Motivo.INVALIDO, Motivo.INVALIDO, Motivo.SUPRESSAO, Motivo.DUPLICADO, null);
        var n = DestinatariosCampanha.contar(alvos);
        assertThat(n.total()).isEqualTo(2);
        assertThat(n.selecionados()).isEqualTo(8);
        assertThat(n.descadastrados()).isEqualTo(1);
        assertThat(n.bounces()).isEqualTo(1);
        assertThat(n.invalidos()).isEqualTo(2);
        assertThat(n.suprimidos()).isEqualTo(1);
        assertThat(n.duplicados()).isEqualTo(1);
        assertThat(n.porCategoria()).extracting(p -> p.nome() + ":" + p.total())
                .containsExactly("Previdenciário:1", "Trabalhista:1");
    }

    @Test
    void suprimidoNaoContaComoRepetido() {
        CategoriaContato c = categoria(1L, "X");
        var alvos = DestinatariosCampanha.classificar(List.of(contato(c, "A", "a@x.com", StatusContato.DESCADASTRADO),
                contato(c, "A2", "a@x.com", StatusContato.ATIVO)), Set.of());
        // o primeiro esta descadastrado: o segundo (mesmo e-mail, ativo) nao e repetido de ninguem que recebe
        assertThat(alvos).extracting(DestinatariosCampanha.Alvo::motivo).containsExactly(Motivo.DESCADASTRADO, null);
    }

    private static CategoriaContato categoria(Long id, String nome) {
        CategoriaContato c = new CategoriaContato();
        c.setId(id);
        c.setNome(nome);
        return c;
    }

    private static Contato contato(CategoriaContato cat, String nome, String email, StatusContato status) {
        Contato c = new Contato();
        c.setCategoria(cat);
        c.setNome(nome);
        c.setEmail(email);
        c.setEmailNormalizado(email.trim().toLowerCase());
        c.setStatus(status);
        return c;
    }
}
