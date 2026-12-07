package com.nexordem.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.nexordem.exceptions.NegocioException;

class TemplateEmailTest {

    private final TemplateEmail t = new TemplateEmail();

    @Test
    void escapaValoresEDesligaTriploBigode() {
        String html = t.corpo("<p>Olá, {{participante.nome}}! {{{participante.nome}}} {{&participante.nome}}</p>",
                Map.of("participante.nome", "<script>alert(1)</script>Ana"), Map.of(), "Unidade");
        assertThat(html).doesNotContain("<script>").contains("&lt;script&gt;").contains("Ana");
    }

    @Test
    void variavelBrutaEntraComoHtmlEDesconhecidaFicaVazia() {
        String html = t.corpo("<p>{{inscricao.qrcode}}</p><p>[{{nao.existe}}]</p>", Map.of(),
                Map.of("inscricao.qrcode", "<img src=\"cid:qrcode\">"), "Unidade");
        assertThat(html).contains("<img src=\"cid:qrcode\">").contains("[]");
    }

    @Test
    void removeTagsPerigosasDoModelo() {
        String html = t.corpo("<p onclick=\"x()\">Oi</p><script>roubar()</script><a href=\"javascript:x\">a</a>",
                Map.of(), Map.of(), null);
        assertThat(html).doesNotContain("onclick").doesNotContain("roubar").doesNotContain("javascript:");
    }

    @Test
    void assuntoSemTagsEComAcentos() {
        assertThat(t.assunto("Inscrição: {{evento.titulo}}", Map.of("evento.titulo", "Ética & <b>Prática</b>")))
                .isEqualTo("Inscrição: Ética & <b>Prática</b>");
    }

    @Test
    void modeloMalEscritoEhRecusado() {
        assertThatThrownBy(() -> t.validar("{{#evento}}sem fechar")).isInstanceOf(NegocioException.class);
    }

    @Test
    void cargaHorariaPorExtenso() {
        assertThat(ContextoEmail.cargaHoraria(480)).isEqualTo("8 horas");
        assertThat(ContextoEmail.cargaHoraria(90)).isEqualTo("1 hora e 30 minutos");
        assertThat(ContextoEmail.cargaHoraria(45)).isEqualTo("45 minutos");
        assertThat(ContextoEmail.primeiroNome("  Maria  Souza")).isEqualTo("Maria");
    }
}
