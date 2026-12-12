package com.nexordem.variaveis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** Trechos condicionais: secoes {{#x}} e blocos marcados com "Exibir so se..." no editor. */
class CondicoesTest {

    private static final Map<String, String> VALORES = Map.of("evento.linkTransmissao", "https://live",
            "evento.endereco", "", "inscricao.motivo", "  ");
    private static final Map<String, String> BRUTOS = Map.of("inscricao.qrcode", "<img>");

    @Test
    void secoesMostramOuEscondemConformeOValor() {
        String t = "A{{#evento.linkTransmissao}}[ao vivo]{{/evento.linkTransmissao}}"
                + "{{#evento.endereco}}[endereco]{{/evento.endereco}}{{^evento.endereco}}[sem endereco]{{/evento.endereco}}"
                + "{{#inscricao.motivo}}[motivo]{{/inscricao.motivo}}{{#inscricao.qrcode}}[qr]{{/inscricao.qrcode}}";
        assertThat(Condicoes.secoes(t, VALORES, BRUTOS)).isEqualTo("A[ao vivo][sem endereco][qr]");
    }

    @Test
    void secoesUmaDentroDaOutra() {
        String t = "{{#evento.linkTransmissao}}x{{#evento.endereco}}y{{/evento.endereco}}z{{/evento.linkTransmissao}}";
        assertThat(Condicoes.secoes(t, VALORES, BRUTOS)).isEqualTo("xz");
    }

    @Test
    void blocosMarcadosNoEditorSaemQuandoACondicaoNaoVale() {
        String html = "<html><body><div class=\"a nx-se-evento__endereco\"><p>Endereço</p></div>"
                + "<div class=\"nx-se-evento__linkTransmissao\"><p>Ao vivo</p></div>"
                + "<div class=\"nx-senao-evento__endereco\"><p>Sem endereço</p></div>"
                + "<!--[if mso | IE]><td class=\"nx-se-evento__endereco-outlook\"><![endif]--></body></html>";
        String r = Condicoes.blocos(html, VALORES, BRUTOS);
        assertThat(r).doesNotContain("<p>Endereço</p>").contains("Ao vivo").contains("Sem endereço")
                .contains("[if mso | IE]");
    }

    @Test
    void nomesParaAValidacao() {
        assertThat(Condicoes.nomes("{{#evento.local}}x{{/evento.local}}<div class=\"nx-se-evento__bannerUrl\">"
                + "<td class=\"nx-se-evento__bannerUrl-outlook\">")).containsExactly("evento.local", "evento.bannerUrl");
        assertThat(Condicoes.classe("evento.linkTransmissao", false)).isEqualTo("nx-se-evento__linkTransmissao");
    }
}
