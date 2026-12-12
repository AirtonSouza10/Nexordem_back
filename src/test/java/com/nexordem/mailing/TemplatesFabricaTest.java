package com.nexordem.mailing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.nexordem.mailing.dto.VerificacaoEmailDTO;
import com.nexordem.mailing.email.ChecagensEmail;
import com.nexordem.mailing.email.ContextoMailing;
import com.nexordem.mailing.email.SanitizadorHtmlEmail;
import com.nexordem.mailing.service.TemplatesFabrica;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Renderizacao dos templates de fabrica: HTML valido e atualizado, CSS inline, 600px e descadastro no rodape. */
class TemplatesFabricaTest {

    private static final Set<String> VARIAVEIS = com.nexordem.variaveis.CatalogoVariaveis
            .de(com.nexordem.variaveis.ContextoVariaveis.MAILING_CONTATO).stream()
            .map(com.nexordem.variaveis.DefinicaoVariavel::chave)
            .collect(Collectors.toSet());

    private static List<TemplatesFabrica.Definicao> definicoes() {
        return JsonMapper.builder().build().readValue(TemplatesFabrica.ler("templates.json"),
                new TypeReference<List<TemplatesFabrica.Definicao>>() {
                });
    }

    @Test
    void seisTemplatesDeFabricaComCategoriasDiferentes() {
        List<TemplatesFabrica.Definicao> defs = definicoes();
        assertThat(defs).hasSize(6);
        assertThat(defs.stream().map(TemplatesFabrica.Definicao::categoria).distinct()).hasSizeGreaterThanOrEqualTo(5);
        assertThat(defs).allSatisfy(d -> {
            assertThat(d.nome()).isNotBlank();
            assertThat(d.assunto()).isNotBlank();
            assertThat(new ClassPathResource(TemplatesFabrica.PASTA + "miniaturas/" + d.chave() + ".jpg").exists())
                    .as("miniatura de %s", d.chave()).isTrue();
        });
    }

    @Test
    void htmlCompiladoDoMjmlAtual() {
        for (TemplatesFabrica.Definicao d : definicoes()) {
            String mjml = TemplatesFabrica.ler(d.chave() + ".mjml");
            String html = TemplatesFabrica.ler(d.chave() + ".html");
            assertThat(html).as("%s.html desatualizado: rode scripts/compilar-templates-mailing.mjs", d.chave())
                    .startsWith("<!-- mjml-sha256:" + TemplatesFabrica.sha256(mjml) + " -->");
        }
    }

    @Test
    void htmlCompativelComEmail() {
        for (TemplatesFabrica.Definicao d : definicoes()) {
            String html = TemplatesFabrica.semCabecalho(TemplatesFabrica.ler(d.chave() + ".html"));
            String mjml = TemplatesFabrica.ler(d.chave() + ".mjml");
            Document doc = Jsoup.parse(html);
            String nome = d.chave();
            assertThat(doc.select("table").size()).as(nome).isGreaterThan(5);
            // CSS inline nos elementos (nao depende so do <style>)
            assertThat(doc.select("td[style], div[style]").size()).as(nome).isGreaterThan(10);
            assertThat(html).as(nome).contains("max-width:600px").doesNotContain("<script");
            // rodape com descadastro e preferencias
            assertThat(doc.select("a[href=\"{{link.descadastro}}\"]")).as(nome).hasSize(1);
            assertThat(doc.select("a[href=\"{{link.preferencias}}\"]")).as(nome).hasSize(1);
            assertThat(mjml).as(nome).contains("css-class=\"nx-rodape\"").contains("nx-editavel");
            // imagens com alt e apontando para arquivos que existem
            for (Element img : doc.select("img")) {
                assertThat(img.attr("alt")).as("alt em %s", nome).isNotBlank();
            }
            Matcher m = Pattern.compile(TemplatesFabrica.TOKEN_IMAGENS + "([a-z0-9-]+\\.jpg)").matcher(html);
            while (m.find()) {
                assertThat(new ClassPathResource(TemplatesFabrica.PASTA + "imagens/" + m.group(1)).exists())
                        .as("imagem %s", m.group(1)).isTrue();
            }
            // passa nas checagens de envio (sem erro e sem variavel desconhecida)
            VerificacaoEmailDTO v = ChecagensEmail.verificar(d.assunto(), SanitizadorHtmlEmail.limpar(html), VARIAVEIS);
            assertThat(v.podeEnviar()).as(nome).isTrue();
            assertThat(v.itens()).as(nome).noneMatch(i -> i.codigo().equals("VARIAVEL_DESCONHECIDA")
                    || i.codigo().equals("IMAGEM_SEM_ALT") || i.codigo().equals("HTML_GRANDE"));
        }
    }
}
