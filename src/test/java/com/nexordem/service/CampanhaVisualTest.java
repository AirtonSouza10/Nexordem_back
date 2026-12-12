package com.nexordem.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.nexordem.email.TemplateEmail;

/** Campanha do evento feita no editor visual: variaveis, condicoes, pre-header e descadastro garantido. */
class CampanhaVisualTest {

    private static final String DOC = """
            <!doctype html><html><body>
            <div class="nx-se-evento__linkTransmissao"><a href="{{evento.linkTransmissao}}">Ao vivo</a></div>
            <p>Olá, {{participante.primeiroNome}}!</p>
            <div class="nx-rodape"><table><tr><td><div style="font-size:12px">Unidade X<br>Aviso</div></td></tr></table></div>
            </body></html>""";

    @Test
    void preencheVariaveisTiraBlocoSemValorEAcrescentaODescadastroNoRodape() {
        Map<String, String> v = new HashMap<>();
        v.put("participante.primeiroNome", "Ana");
        v.put("evento.titulo", "Congresso");
        var r = CampanhaEmailService.renderizarVisual(
                new CampanhaEmailService.Conteudo("Novidades de {{evento.titulo}}", DOC, true, "Para {{participante.primeiroNome}}"),
                v, Map.of());
        assertThat(r.assunto()).isEqualTo("Novidades de Congresso");
        assertThat(r.corpo()).contains("Olá, Ana!").doesNotContain("Ao vivo").contains("Para Ana");
        assertThat(r.corpo()).contains(TemplateEmail.LINK_DESCADASTRO).contains("Não quero mais receber comunicados");
        assertThat(r.corpo().indexOf(TemplateEmail.LINK_DESCADASTRO)).isGreaterThan(r.corpo().indexOf("nx-rodape"));
    }

    @Test
    void usaODescadastroDoTemplateQuandoEleJaTem() {
        String doc = "<html><body><p>Oi</p><a href=\"{{link.descadastro}}\">Sair da lista</a></body></html>";
        var r = CampanhaEmailService.renderizarVisual(new CampanhaEmailService.Conteudo("Oi", doc, true, null),
                new HashMap<>(), Map.of());
        assertThat(r.corpo()).contains("href=\"" + TemplateEmail.LINK_DESCADASTRO + "\"").contains("Sair da lista")
                .doesNotContain("Não quero mais receber comunicados");
    }

    @Test
    void semRodapeODescadastroVaiParaOFim() {
        var r = CampanhaEmailService.renderizarVisual(
                new CampanhaEmailService.Conteudo("Oi", "<html><body><p>Oi</p></body></html>", true, null), new HashMap<>(),
                Map.of());
        assertThat(r.corpo()).contains(TemplateEmail.LINK_DESCADASTRO);
    }
}
