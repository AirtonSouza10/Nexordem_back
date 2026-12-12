package com.nexordem.mailing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.nexordem.email.TemplateEmail;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.mailing.dto.ChecagemEmailDTO;
import com.nexordem.mailing.dto.VerificacaoEmailDTO;
import com.nexordem.mailing.email.ChecagensEmail;
import com.nexordem.variaveis.MotorVariaveis;
import com.nexordem.mailing.email.SanitizadorHtmlEmail;
import com.nexordem.mailing.email.TextoPlano;
import com.nexordem.mailing.service.OtimizadorImagem;

class EditorEmailRegrasTest {

    private static final Set<String> CONHECIDAS = Set.of("contato.nome", "contato.primeiroNome", "link.descadastro",
            "unidade.nome");

    // ---------- variaveis ----------

    @Test
    void variavelComValorPadraoUsaOPadraoSoQuandoVazia() {
        String html = "<p>Olá, {{contato.primeiroNome | \"Prezado(a)\"}}!</p>";
        assertThat(MotorVariaveis.html(html, Map.of("contato.primeiroNome", "Ana"), Map.of()))
                .isEqualTo("<p>Olá, Ana!</p>");
        assertThat(MotorVariaveis.html(html, Map.of("contato.primeiroNome", " "), Map.of()))
                .isEqualTo("<p>Olá, Prezado(a)!</p>");
        assertThat(MotorVariaveis.html(html, Map.of(), Map.of())).isEqualTo("<p>Olá, Prezado(a)!</p>");
        // aspas gravadas como entidade pelo editor
        assertThat(MotorVariaveis.html("{{contato.nome|&quot;colega&quot;}}", Map.of(), Map.of())).isEqualTo("colega");
        // variavel sem padrao e sem valor some
        assertThat(MotorVariaveis.html("[{{contato.cargo}}]", Map.of(), Map.of())).isEqualTo("[]");
    }

    @Test
    void valoresSaoEscapadosEBrutosNao() {
        String r = MotorVariaveis.html("<p>{{contato.nome}}</p>{{unidade.logo}}",
                Map.of("contato.nome", "<script>alert(1)</script> & cia"), Map.of("unidade.logo", "<img src=\"x\">"));
        assertThat(r).isEqualTo("<p>&lt;script&gt;alert(1)&lt;/script&gt; &amp; cia</p><img src=\"x\">");
    }

    @Test
    void variavelCodificadaNoLinkEDecodificada() {
        String r = MotorVariaveis.html("<a href=\"%7B%7Blink.descadastro%7D%7D\">sair</a>",
                Map.of("link.descadastro", "https://x.com/d/abc"), Map.of());
        assertThat(r).isEqualTo("<a href=\"https://x.com/d/abc\">sair</a>");
    }

    @Test
    void assuntoETextoPuroSemEscape() {
        assertThat(MotorVariaveis.texto("Olá {{contato.primeiroNome | \"colega\"}}, novidades & mais\n",
                Map.of("contato.primeiroNome", "José"))).isEqualTo("Olá José, novidades & mais");
    }

    @Test
    void motorDosEventosTambemAceitaValorPadrao() {
        TemplateEmail t = new TemplateEmail();
        t.validar("Olá {{participante.primeiroNome | \"participante\"}}");
        assertThat(t.assunto("Olá {{participante.primeiroNome | \"participante\"}}", Map.of()))
                .isEqualTo("Olá participante");
        assertThat(t.assunto("Olá {{participante.primeiroNome | \"participante\"}}",
                Map.of("participante.primeiroNome", "Ana"))).isEqualTo("Olá Ana");
    }

    // ---------- sanitizacao ----------

    @Test
    void sanitizacaoRemoveScriptsEventosEProtocolosPerigosos() {
        String sujo = """
                <!doctype html><html><head><style>p{color:red} .x{background:url(javascript:alert(1))}</style>
                <link rel="stylesheet" href="https://fonts.googleapis.com/css?family=Inter">
                <link rel="stylesheet" href="https://malicioso.com/x.css">
                <meta http-equiv="refresh" content="0;url=https://x"></head>
                <body onload="alert(1)"><script>alert(1)</script><iframe src="https://x"></iframe>
                <form action="https://x"><input name="a"></form>
                <!--[if mso]><table><tr><td><![endif]-->
                <!--[if mso]><script>alert(1)</script><![endif]-->
                <p onclick="x()" style="color:blue">Oi</p>
                <a href="javascript:alert(1)">a</a><a href="  JaVa&#x09;script:alert(1)">b</a>
                <a href="https://ok.com">ok</a><a href="mailto:a@b.com">m</a><a href="{{link.descadastro}}">d</a>
                <img src="data:image/png;base64,AAAA" alt="x"><img src="data:text/html;base64,AAAA" alt="y">
                <div style="width:expression(alert(1))">z</div><svg><script>1</script></svg>
                </body></html>""";
        String limpo = SanitizadorHtmlEmail.limpar(sujo);
        assertThat(limpo).doesNotContainIgnoringCase("<script").doesNotContain("onload").doesNotContain("onclick")
                .doesNotContain("<iframe").doesNotContain("<form").doesNotContain("<input")
                .doesNotContainIgnoringCase("javascript:").doesNotContain("malicioso.com").doesNotContain("refresh")
                .doesNotContain("expression(").doesNotContain("data:text/html").doesNotContain("<svg");
        assertThat(limpo).contains("fonts.googleapis.com").contains("<!--[if mso]><table><tr><td><![endif]-->")
                .contains("href=\"https://ok.com\"").contains("href=\"mailto:a@b.com\"")
                .contains("href=\"{{link.descadastro}}\"").contains("data:image/png;base64,AAAA")
                .contains("style=\"color:blue\"").containsIgnoringCase("<!doctype html>");
    }

    @Test
    void htmlVazioOuGrandeDemaisERecusado() {
        assertThatThrownBy(() -> SanitizadorHtmlEmail.limpar(" ")).isInstanceOf(NegocioException.class);
        assertThatThrownBy(() -> SanitizadorHtmlEmail.limpar("x".repeat(SanitizadorHtmlEmail.TAMANHO_MAXIMO + 1)))
                .isInstanceOf(NegocioException.class);
    }

    // ---------- checagens ----------

    @Test
    void semLinkDeDescadastroBloqueia() {
        VerificacaoEmailDTO v = ChecagensEmail.verificar("Assunto", "<p>Oi</p>", CONHECIDAS);
        assertThat(v.podeEnviar()).isFalse();
        assertThat(v.itens()).extracting(ChecagemEmailDTO::codigo).contains("SEM_DESCADASTRO");

        VerificacaoEmailDTO ok = ChecagensEmail.verificar("Assunto",
                "<p>Oi</p><a href=\"%7B%7Blink.descadastro%7D%7D\">Descadastrar</a>", CONHECIDAS);
        assertThat(ok.podeEnviar()).isTrue();
        assertThat(ok.itens()).isEmpty();
    }

    @Test
    void assuntoVazioEVariavelDesconhecidaBloqueiamEAlertasNao() {
        String html = """
                <a href="{{link.descadastro}}">sair</a>
                <img src="https://x.com/banner.png" width="600"><img src="https://x.com/fb.png" width="24">
                <a href="#">vazio</a><a href="https://">sem endereco</a><a href="htp:/errado">ruim</a><a href="https://ok.com.br/a?b={{contato.nome}}">ok</a>
                <a href="mailto:contato@oab.org.br">mail</a><a href="tel:+55 61 3333-4444">tel</a>
                <p>{{contato.inexistente}}</p>""";
        VerificacaoEmailDTO v = ChecagensEmail.verificar("", html, CONHECIDAS);
        assertThat(v.podeEnviar()).isFalse();
        assertThat(v.itens()).extracting(ChecagemEmailDTO::codigo).containsExactly("ASSUNTO_VAZIO", "IMAGEM_SEM_ALT",
                "LINK_VAZIO", "LINK_INVALIDO", "VARIAVEL_DESCONHECIDA");
        assertThat(v.itens().get(1).exemplos()).containsExactly("banner.png");
        assertThat(v.itens().get(3).exemplos()).containsExactly("htp:/errado");
        assertThat(v.itens().get(2).exemplos()).containsExactly("vazio", "sem endereco");
        assertThat(v.itens().get(4).exemplos()).containsExactly("{{contato.inexistente}}");

        // variavel desconhecida bloqueia o envio; sem ela, os alertas que sobram nao bloqueiam
        assertThat(ChecagensEmail.verificar("Novidades", html, CONHECIDAS).podeEnviar()).isFalse();
        VerificacaoEmailDTO alertas = ChecagensEmail.verificar("Novidades",
                html.replace("{{contato.inexistente}}", ""), CONHECIDAS);
        assertThat(alertas.podeEnviar()).isTrue();
    }

    @Test
    void variavelDesconhecidaNoAssuntoTambemBloqueia() {
        VerificacaoEmailDTO v = ChecagensEmail.verificar("Oi {{contato.apelido}}",
                "<a href=\"{{link.descadastro}}\">sair</a>", CONHECIDAS);
        assertThat(v.podeEnviar()).isFalse();
        assertThat(v.itens()).extracting(ChecagemEmailDTO::codigo).containsExactly("VARIAVEL_DESCONHECIDA");
    }

    @Test
    void htmlAcimaDoLimiteDoGmailGeraAlerta() {
        String html = "<a href=\"{{link.descadastro}}\">x</a><p>" + "a".repeat(ChecagensEmail.LIMITE_GMAIL) + "</p>";
        VerificacaoEmailDTO v = ChecagensEmail.verificar("A", html, CONHECIDAS);
        assertThat(v.itens()).extracting(ChecagemEmailDTO::codigo).containsExactly("HTML_GRANDE");
        assertThat(v.podeEnviar()).isTrue();
    }

    @Test
    void textoPlanoTemLinhasELinks() {
        String html = """
                <html><head><style>p{}</style></head><body><div style="display:none">preheader</div>
                <h1>Título</h1><p>Primeira linha<br>segunda</p>
                <p>Veja <a href="https://oab.org.br/agenda">a agenda</a>.</p>
                <table><tr><td>Célula</td></tr></table></body></html>""";
        assertThat(TextoPlano.gerar(html))
                .isEqualTo("Título\nPrimeira linha\nsegunda\nVeja a agenda (https://oab.org.br/agenda).\nCélula");
    }

    // ---------- imagens ----------

    @Test
    void imagemLargaEReduzidaPara1200EOpacaViraJpeg() throws Exception {
        OtimizadorImagem o = new OtimizadorImagem();
        BufferedImage img = new BufferedImage(2400, 1200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.ORANGE);
        g.fillRect(0, 0, 2400, 1200);
        g.dispose();
        OtimizadorImagem.Imagem r = o.otimizar(png(img), "image/png");
        assertThat(r.largura()).isEqualTo(1200);
        assertThat(r.altura()).isEqualTo(600);
        assertThat(r.contentType()).isEqualTo("image/jpeg");
        BufferedImage lida = ImageIO.read(new ByteArrayInputStream(r.conteudo()));
        assertThat(lida.getWidth()).isEqualTo(1200);
    }

    @Test
    void imagemComTransparenciaContinuaPngEPequenaMantemTamanho() throws Exception {
        OtimizadorImagem o = new OtimizadorImagem();
        BufferedImage img = new BufferedImage(300, 100, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0, 0, 255, 128));
        g.fillRect(0, 0, 150, 100);
        g.dispose();
        OtimizadorImagem.Imagem r = o.otimizar(png(img), "image/png");
        assertThat(r.contentType()).isEqualTo("image/png");
        assertThat(r.largura()).isEqualTo(300);
        assertThat(r.altura()).isEqualTo(100);
    }

    @Test
    void arquivoQueNaoEImagemERecusado() {
        assertThatThrownBy(() -> new OtimizadorImagem().otimizar("nao sou imagem".getBytes(), "image/png"))
                .isInstanceOf(NegocioException.class).hasMessageContaining("Não foi possível ler a imagem");
    }

    static byte[] png(BufferedImage img) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
