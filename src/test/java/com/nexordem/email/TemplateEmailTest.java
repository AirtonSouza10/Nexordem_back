package com.nexordem.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.nexordem.exceptions.NegocioException;

class TemplateEmailTest {

    private final TemplateEmail t = new TemplateEmail();
    private static final MarcaEmail.Marca MARCA = new MarcaEmail.Marca("Subseção de Ceilândia",
            "https://api.exemplo/api/v1/publico/arquivos/0b7c5a52-6a52-4c1c-9a39-3c2f4f0d6b11", 173, 48,
            "Instituto \"Ágora\"");

    @Test
    void layoutComLogoDaUnidadeRodapeEDescadastro() {
        String html = t.corpoComunicado("<p>Olá {{unidade.nome}}</p>{{unidade.logo}}",
                Map.of("unidade.nome", "Ceilândia"), Map.of("unidade.logo", MARCA.img()), MARCA);
        // cabecalho: logo por URL absoluta, com largura/altura em atributo (Outlook) e alt escapado
        assertThat(html).contains("src=\"https://api.exemplo/api/v1/publico/arquivos/0b7c5a52")
                .contains("width=\"173\" height=\"48\"").contains("alt=\"Instituto &quot;Ágora&quot;\"")
                .contains(MarcaEmail.ATRIBUTO);
        // a variavel {{unidade.logo}} tambem vira a imagem
        assertThat(html.split("data-nx-logo", -1)).hasSize(3);
        // tabelas com CSS inline, faixa teal, rodape com unidade e "Enviado via Nexordem", descadastro
        assertThat(html).contains("role=\"presentation\"").contains("background:#12a594")
                .contains("Subseção de Ceilândia").contains("Enviado via").contains(">Nexordem</span>")
                .contains(TemplateEmail.LINK_DESCADASTRO).doesNotContain("<style");
    }

    @Test
    void escapaValoresEDesligaTriploBigode() {
        String html = t.corpo("<p>Olá, {{participante.nome}}! {{{participante.nome}}} {{&participante.nome}}</p>",
                Map.of("participante.nome", "<script>alert(1)</script>Ana"), Map.of(), MARCA);
        assertThat(html).doesNotContain("<script>").contains("&lt;script&gt;").contains("Ana");
    }

    @Test
    void variavelBrutaEntraComoHtmlEDesconhecidaFicaVazia() {
        String html = t.corpo("<p>{{inscricao.qrcode}}</p><p>[{{nao.existe}}]</p>", Map.of(),
                Map.of("inscricao.qrcode", "<img src=\"cid:qrcode\">"), MARCA);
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
