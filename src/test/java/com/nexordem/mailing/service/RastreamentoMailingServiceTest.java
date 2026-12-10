package com.nexordem.mailing.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

class RastreamentoMailingServiceTest {

    private RastreamentoMailingService service;

    @BeforeEach
    void preparar() {
        service = new RastreamentoMailingService(Mockito.mock(NamedParameterJdbcTemplate.class));
        ReflectionTestUtils.setField(service, "apiUrl", "https://api.exemplo");
        ReflectionTestUtils.setField(service, "frontUrl", "https://app.exemplo");
    }

    @Test
    void soLinksComEnderecoEForaDoProprioMailing() {
        assertThat(service.rastreavel("https://exemplo.org/a?b=1")).isTrue();
        assertThat(service.rastreavel("http://exemplo.org")).isTrue();
        assertThat(service.rastreavel("https://")).isFalse();
        assertThat(service.rastreavel("mailto:a@b.c")).isFalse();
        assertThat(service.rastreavel("https://app.exemplo/m/descadastro/abc")).isFalse();
        assertThat(service.rastreavel("https://api.exemplo/api/v1/publico/mailing/ver/x")).isFalse();
        assertThat(service.rastreavel("https://exemplo.org/" + "x".repeat(2100))).isFalse();
    }

    @Test
    void reescreveCadaLinkUmaVezPorUrlEPoePixelAntesDoFimDoBody() {
        Map<String, Long> cache = new HashMap<>();
        AtomicLong ids = new AtomicLong(10);
        cache.put("https://exemplo.org/a?x=1&y=2", ids.incrementAndGet());
        cache.put("https://exemplo.org/b", ids.incrementAndGet());
        String html = "<body><a class=\"btn\" href=\"https://exemplo.org/a?x=1&amp;y=2\">A</a>"
                + "<a href='https://exemplo.org/b'>B</a><a href=\"https://exemplo.org/a?x=1&amp;y=2\">A2</a>"
                + "<a href=\"https://\">vazio</a></body>";
        String r = service.reescreverLinks(1L, "TOKEN", html, cache);
        assertThat(r).contains("href=\"https://api.exemplo/api/v1/publico/mailing/r/TOKEN/11\">A<")
                .contains("href='https://api.exemplo/api/v1/publico/mailing/r/TOKEN/12'")
                .contains("r/TOKEN/11\">A2<").contains("href=\"https://\"");
        String p = service.inserirPixel(r, "TOKEN");
        assertThat(p).endsWith("<img src=\"https://api.exemplo/api/v1/publico/mailing/t/o/TOKEN.gif\" width=\"1\""
                + " height=\"1\" alt=\"\" style=\"display:block;width:1px;height:1px;border:0;\" /></body>");
    }

    @Test
    void taxasComUmaCasa() {
        assertThat(RelatoriosMailingService.taxa(2, 3)).isEqualTo(66.7);
        assertThat(RelatoriosMailingService.taxa(0, 0)).isEqualTo(0.0);
    }
}
