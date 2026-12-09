package com.nexordem.mailing.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.entidade.TemplateMailingVersao;
import com.nexordem.mailing.enumerator.CategoriaTemplate;
import com.nexordem.mailing.enumerator.ModoEdicao;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.mailing.repository.TemplateMailingVersaoRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Carrega os templates de fabrica (src/main/resources/mailing/templates) na subida: cria os que faltam e atualiza
 * os que mudaram (o conteudo anterior vira uma versao). As imagens ficam em /api/v1/publico/mailing/templates.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TemplatesFabrica {

    public static final String PASTA = "mailing/templates/";
    public static final String TOKEN_IMAGENS = "__IMAGENS__";
    public static final String CAMINHO_PUBLICO = "/api/v1/publico/mailing/templates/";

    public record Definicao(String chave, String nome, String descricao, CategoriaTemplate categoria, ModoEdicao modo,
            String assunto, String preHeader) {
    }

    private final TemplateMailingRepository repository;
    private final TemplateMailingVersaoRepository versoes;
    private final ObjectMapper json;

    @Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void carregar() {
        for (Definicao d : definicoes()) {
            String mjml = trocarImagens(ler(d.chave() + ".mjml"));
            String html = trocarImagens(semCabecalho(ler(d.chave() + ".html")));
            String hash = sha256(json.writeValueAsString(d) + mjml + html);
            TemplateMailing t = repository.findByChave(d.chave()).orElse(null);
            if (t != null && hash.equals(t.getHashOrigem())) {
                continue;
            }
            if (t == null) {
                t = new TemplateMailing();
                t.setChave(d.chave());
                t.setSistema(true);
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
            t.setCategoria(d.categoria());
            t.setModoEdicao(d.modo());
            t.setAssunto(d.assunto());
            t.setPreHeader(d.preHeader());
            t.setMjml(mjml);
            t.setConteudoJson(null);
            t.setHtmlCompilado(html);
            t.setThumbnailUrl(CAMINHO_PUBLICO + "miniaturas/" + d.chave() + ".jpg");
            t.setAtivo(true);
            t.setHashOrigem(hash);
            repository.save(t);
            log.info("Template de fabrica do mailing carregado: {} (versao {})", d.chave(), t.getVersao());
        }
    }

    public List<Definicao> definicoes() {
        return json.readValue(ler("templates.json"), new TypeReference<List<Definicao>>() {
        });
    }

    /** O HTML compilado comeca com o comentario do hash do MJML de origem. */
    public static String semCabecalho(String html) {
        return html.startsWith("<!-- mjml-sha256:") ? html.substring(html.indexOf("-->") + 3).stripLeading() : html;
    }

    private String trocarImagens(String s) {
        String base = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
        return s.replace(TOKEN_IMAGENS, base + CAMINHO_PUBLICO + "imagens/");
    }

    public static String ler(String arquivo) {
        try (InputStream in = new ClassPathResource(PASTA + arquivo).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
