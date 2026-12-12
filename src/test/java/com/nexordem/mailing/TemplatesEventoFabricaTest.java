package com.nexordem.mailing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.nexordem.entidade.ModeloEmail;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.service.TemplatesEventoFabrica;
import com.nexordem.mailing.service.TemplatesFabrica;
import com.nexordem.variaveis.ContextoVariaveis;
import com.nexordem.variaveis.VariavelRegistry;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Templates de fabrica dos e-mails dos eventos: um por finalidade em cada linha visual, HTML atualizado e valido. */
class TemplatesEventoFabricaTest {

    private static List<TemplatesEventoFabrica.Definicao> definicoes() {
        return JsonMapper.builder().build().readValue(TemplatesEventoFabrica.ler("templates.json"),
                new TypeReference<List<TemplatesEventoFabrica.Definicao>>() {
                });
    }

    @Test
    void umTemplatePorFinalidadeEmCadaLinhaEUmPadraoPorFinalidade() {
        List<TemplatesEventoFabrica.Definicao> defs = definicoes();
        Set<String> linhas = defs.stream().map(TemplatesEventoFabrica.Definicao::linha).collect(Collectors.toSet());
        assertThat(linhas).containsExactlyInAnyOrder("institucional", "moderno");
        List<TemplatesEventoFabrica.Definicao> transacionais = defs.stream()
                .filter(d -> d.escopoOuPadrao() == EscopoTemplate.EVENTO_TRANSACIONAL).toList();
        for (String l : linhas) {
            assertThat(defs.stream().filter(d -> d.linha().equals(l) && d.escopoOuPadrao() == EscopoTemplate.EVENTO_DIVULGACAO))
                    .as("3 de divulgação em %s", l).hasSize(3)
                    .allSatisfy(d -> assertThat(d.padrao()).isFalse());
            assertThat(transacionais.stream().filter(d -> d.linha().equals(l)).map(TemplatesEventoFabrica.Definicao::finalidade)
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(FinalidadeEmailEvento.class))))
                    .as(l).isEqualTo(EnumSet.allOf(FinalidadeEmailEvento.class));
        }
        for (FinalidadeEmailEvento f : FinalidadeEmailEvento.values()) {
            assertThat(transacionais.stream().filter(d -> d.finalidade() == f && d.padrao())).as(f.name()).hasSize(1);
        }
        assertThat(defs).allSatisfy(d -> {
            assertThat(d.assunto()).isNotBlank();
            assertThat(d.preHeader()).isNotBlank();
            assertThat(new ClassPathResource(TemplatesEventoFabrica.PASTA + "miniaturas/" + d.chave() + ".jpg").exists())
                    .as("miniatura de %s", d.chave()).isTrue();
        });
    }

    @Test
    void htmlCompiladoDoMjmlAtual() {
        for (TemplatesEventoFabrica.Definicao d : definicoes()) {
            String mjml = TemplatesEventoFabrica.ler(d.chave() + ".mjml");
            assertThat(TemplatesEventoFabrica.ler(d.chave() + ".html"))
                    .as("%s.html desatualizado: rode scripts/compilar-templates-mailing.mjs", d.chave())
                    .startsWith("<!-- mjml-sha256:" + TemplatesFabrica.sha256(mjml) + " -->");
        }
    }

    @Test
    void htmlTransacionalCompativelESoComVariaveisDeEvento() {
        VariavelRegistry registro = new VariavelRegistry(null);
        for (TemplatesEventoFabrica.Definicao d : definicoes()) {
            String html = TemplatesFabrica.semCabecalho(TemplatesEventoFabrica.ler(d.chave() + ".html"));
            Document doc = Jsoup.parse(html);
            String nome = d.chave();
            assertThat(html.length()).as("%s abaixo de 100 KB", nome).isLessThan(100 * 1024);
            assertThat(html).as(nome).contains("max-width:600px").doesNotContain("<script");
            if (d.escopoOuPadrao() == EscopoTemplate.EVENTO_DIVULGACAO) {
                // comunicado: sempre com o descadastro
                assertThat(html).as(nome).contains("{{link.descadastro}}");
            } else {
                assertThat(html).as(nome).doesNotContain("link.descadastro").contains("por causa da sua inscrição");
            }
            assertThat(doc.select(".nx-rodape")).as(nome).isNotEmpty();
            assertThat(doc.select("img")).allSatisfy(img -> assertThat(img.attr("alt")).as(nome).isNotBlank());
            assertThat(registro.problemas(ContextoVariaveis.EVENTO_INSCRICAO, null, d.assunto(), d.preHeader(), html))
                    .as(nome).isEmpty();
        }
    }

    @Test
    void soOModeloAntigoNuncaEditadoETrocadoPeloNovo() {
        ModeloEmail m = new ModeloEmail();
        m.setAssunto("Inscrição confirmada: {{evento.titulo}}");
        m.setCorpoHtml("<p>alterado pela equipe</p>");
        assertThat(TemplatesEventoFabrica.original(m)).isFalse();
    }
}
