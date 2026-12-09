package com.nexordem.mailing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

import com.nexordem.email.MarcaEmail;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.mailing.dto.AssinaturaConteudoDTO;
import com.nexordem.mailing.dto.AssinaturaConteudoDTO.RedeSocial;
import com.nexordem.mailing.email.RenderizadorAssinatura;
import com.nexordem.mailing.email.SanitizadorHtmlEmail;
import com.nexordem.mailing.enumerator.LayoutAssinatura;

class AssinaturaRegrasTest {

    private static AssinaturaConteudoDTO conteudo(String nome, String foto, Boolean logo, List<RedeSocial> redes,
            String banner, LayoutAssinatura layout) {
        return new AssinaturaConteudoDTO(nome, "Presidente", "Subseção de Ceilândia", "(61) 99999-0000",
                "ana@oab.org.br", "oab.org.br", foto, 96, true, logo, redes, banner, 400,
                "https://oab.org.br/evento", "#12A594", layout);
    }

    @Test
    void montaTabelaComDadosEscapadosELinks() {
        String html = RenderizadorAssinatura.html(conteudo("Ana <b>Lima</b> & Cia", "https://cdn.oab.org.br/ana.jpg",
                false, List.of(new RedeSocial("instagram", "https://instagram.com/oab"),
                        new RedeSocial("linkedin", "https://linkedin.com/company/oab")),
                "https://cdn.oab.org.br/banner.jpg", LayoutAssinatura.HORIZONTAL), null);
        Document d = Jsoup.parseBodyFragment(html);
        assertThat(html).contains("Ana &lt;b&gt;Lima&lt;/b&gt; &amp; Cia").doesNotContain("<b>");
        assertThat(d.select("img").first().attr("width")).isEqualTo("96");
        assertThat(d.select("img").first().attr("style")).contains("border-radius:50%");
        assertThat(d.select("a[href=tel:61999990000]")).hasSize(1);
        assertThat(d.select("a[href=mailto:ana@oab.org.br]")).hasSize(1);
        assertThat(d.select("a[href=https://oab.org.br]").text()).isEqualTo("oab.org.br");
        assertThat(d.select("a[href=https://instagram.com/oab]").text()).isEqualTo("Instagram");
        assertThat(d.select("a[href=https://oab.org.br/evento] img").attr("width")).isEqualTo("400");
        // foto ao lado: duas colunas na primeira linha e o banner ocupando as duas
        assertThat(d.select("table > tbody > tr").first().children()).hasSize(2);
        assertThat(d.select("td[colspan=2] img")).hasSize(1);
        // sobrevive ao sanitizador do mailing
        assertThat(SanitizadorHtmlEmail.limpar(html)).contains("nx-assinatura").contains("tel:61999990000");
    }

    @Test
    void layoutVerticalLogoDaUnidadeESemImagem() {
        MarcaEmail.Marca logo = new MarcaEmail.Marca("Ceilândia", "https://api.oab.org.br/logo.png", 120, 48,
                "Logotipo da Ceilândia");
        String vertical = RenderizadorAssinatura.html(conteudo("Ana", null, true, null, null,
                LayoutAssinatura.VERTICAL), logo);
        Document d = Jsoup.parseBodyFragment(vertical);
        assertThat(d.select("img[" + MarcaEmail.ATRIBUTO + "]").attr("src")).isEqualTo("https://api.oab.org.br/logo.png");
        assertThat(d.select("table > tbody > tr")).hasSize(2);

        String semImagem = RenderizadorAssinatura.html(conteudo("Ana", null, false, null, null, null), logo);
        assertThat(Jsoup.parseBodyFragment(semImagem).select("img")).isEmpty();
        assertThat(semImagem).contains("border-left:3px solid #12A594");
    }

    @Test
    void recusaEnderecosPerigosos() {
        assertThatThrownBy(() -> RenderizadorAssinatura.html(conteudo("Ana", "javascript:alert(1)", false, null, null,
                null), null)).isInstanceOf(NegocioException.class).hasMessageContaining("foto");
        assertThatThrownBy(() -> RenderizadorAssinatura.validar(conteudo("Ana", null, false,
                List.of(new RedeSocial("x", "data:text/html,oi")), null, null)))
                .isInstanceOf(NegocioException.class).hasMessageContaining("X");
        assertThatThrownBy(() -> RenderizadorAssinatura.validar(conteudo("Ana", null, false, null,
                "https://x.com/\"onerror=\"alert(1)", null))).isInstanceOf(NegocioException.class);
    }
}
