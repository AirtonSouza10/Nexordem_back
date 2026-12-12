package com.nexordem.mailing.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.entidade.ModeloEmail;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.entidade.TemplateMailingVersao;
import com.nexordem.mailing.enumerator.CategoriaTemplate;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.enumerator.ModoEdicao;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.mailing.repository.TemplateMailingVersaoRepository;
import com.nexordem.repository.ModeloEmailRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Templates de fabrica dos e-mails dos eventos (src/main/resources/eventos/emails, gerados por
 * scripts/gerar-templates-evento.mjs): um por finalidade em duas linhas visuais. Na subida cria os que faltam e
 * atualiza os que mudaram (o conteudo anterior vira uma versao).
 * <p>
 * Troca dos modelos antigos: quando um template marcado como padrao e criado pela primeira vez, ele vira o padrao do
 * sistema da finalidade so se o modelo antigo do sistema ainda estiver igual ao original (nunca editado) e nao
 * houver outro padrao. Quem ja alterou o modelo antigo continua com ele; os modelos antigos criados pelas unidades
 * tambem continuam valendo (ver ResolvedorTemplateEmail).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TemplatesEventoFabrica {

    public static final String PASTA = "eventos/emails/";

    /** SHA-256 de "assunto\ncorpo" dos modelos antigos do sistema como vieram nas migracoes (V11 a V25). */
    static final Set<String> MODELOS_ORIGINAIS = Set.of(
            "bab50d743908a21b1e7d99a0477668dac150293b901edec16441264538039b99",
            "edeaedf9aa40477be03f741a0e53745f58b2dc7f83827dfe654fdb785040d55d",
            "e8a64ffae4d1d899563190721600b7f2c4ae45e24c54fa2f6e37b912cc34669f",
            "694f73547ffb61b8f35cfcbaaf5d91d91a8434791c4290793cfcc2da31d5ca6a",
            "1aa20c3d84dd6e4de7e85416b020c66b4dcdffedb472553972d73b9d48ac5aef",
            "50a8678ef08e5cb26ef9e471b843ae596ac89b9b9af574cedfe22c9d56e2b2e7",
            "18156eaf07042386297022d97a5a3b376a5f3bed00bd263673f9ea8b8592d863");

    public record Definicao(String chave, String nome, String descricao, FinalidadeEmailEvento finalidade,
            String linha, String assunto, String preHeader, boolean padrao, EscopoTemplate escopo) {

        /** Transacional (e-mail automatico) ou de divulgacao (base das campanhas do evento). */
        public EscopoTemplate escopoOuPadrao() {
            return escopo == null ? EscopoTemplate.EVENTO_TRANSACIONAL : escopo;
        }
    }

    private final TemplateMailingRepository repository;
    private final TemplateMailingVersaoRepository versoes;
    private final ModeloEmailRepository modelos;
    private final ObjectMapper json;

    @Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    @EventListener(ApplicationReadyEvent.class)
    @Order(20)
    @Transactional
    public void carregar() {
        for (Definicao d : definicoes()) {
            String mjml = ler(d.chave() + ".mjml");
            String html = TemplatesFabrica.semCabecalho(ler(d.chave() + ".html"));
            String hash = TemplatesFabrica.sha256(json.writeValueAsString(d) + mjml + html);
            TemplateMailing t = repository.findByChave(d.chave()).orElse(null);
            if (t != null && hash.equals(t.getHashOrigem())) {
                continue;
            }
            boolean novo = t == null;
            if (novo) {
                t = new TemplateMailing();
                t.setChave(d.chave());
                t.setSistema(true);
                t.setEscopo(d.escopoOuPadrao());
                t.setFinalidade(d.finalidade());
            } else {
                TemplateMailingVersao v = new TemplateMailingVersao();
                v.setTemplateId(t.getId());
                v.setVersao(t.getVersao());
                v.setConteudoJson(t.getConteudoJson());
                v.setMjml(t.getMjml());
                v.setHtmlCompilado(t.getHtmlCompilado());
                versoes.save(v);
                t.setVersao(t.getVersao() + 1);
            }
            t.setNome(d.nome());
            t.setDescricao(d.descricao());
            t.setCategoria(d.escopoOuPadrao() == EscopoTemplate.EVENTO_DIVULGACAO ? CategoriaTemplate.COMUNICADO
                    : CategoriaTemplate.INSTITUCIONAL);
            t.setModoEdicao(ModoEdicao.LIVRE);
            t.setAssunto(d.assunto());
            t.setPreHeader(d.preHeader());
            t.setMjml(mjml);
            t.setConteudoJson(null);
            t.setHtmlCompilado(html);
            t.setThumbnailUrl(TemplatesFabrica.CAMINHO_PUBLICO + "miniaturas/" + d.chave() + ".jpg");
            t.setAtivo(true);
            t.setHashOrigem(hash);
            if (novo && d.padrao() && d.escopoOuPadrao() == EscopoTemplate.EVENTO_TRANSACIONAL
                    && podeVirarPadrao(d.finalidade())) {
                t.setPadrao(true);
                log.info("E-mail {}: o template de fabrica {} passa a ser o padrao do sistema", d.finalidade(),
                        d.chave());
            }
            repository.saveAndFlush(t);
            log.info("Template de fabrica de evento carregado: {} (versao {})", d.chave(), t.getVersao());
        }
    }

    /** Sem outro padrao do sistema e com o modelo antigo do sistema intocado (ou inexistente). */
    boolean podeVirarPadrao(FinalidadeEmailEvento f) {
        if (repository.padraoDoSistema(f).isPresent()) {
            return false;
        }
        return modelos.ativosPara(f.legado(), null).stream().filter(m -> m.getUnidade() == null)
                .allMatch(TemplatesEventoFabrica::original);
    }

    public static boolean original(ModeloEmail m) {
        return !m.isVisual() && MODELOS_ORIGINAIS.contains(TemplatesFabrica.sha256(m.getAssunto() + "\n" + m.getCorpoHtml()));
    }

    public List<Definicao> definicoes() {
        return json.readValue(ler("templates.json"), new TypeReference<List<Definicao>>() {
        });
    }

    public static String ler(String arquivo) {
        try (InputStream in = new ClassPathResource(PASTA + arquivo).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
