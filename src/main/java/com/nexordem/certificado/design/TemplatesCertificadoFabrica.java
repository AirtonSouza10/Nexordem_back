package com.nexordem.certificado.design;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.entidade.CertificadoTemplate;
import com.nexordem.entidade.CertificadoTemplateVersao;
import com.nexordem.enumerator.CategoriaCertificado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.mailing.enumerator.ModoEdicao;
import com.nexordem.mailing.service.TemplatesFabrica;
import com.nexordem.repository.CertificadoTemplateRepository;
import com.nexordem.repository.CertificadoTemplateVersaoRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Modelos de fabrica do editor visual de certificados (src/main/resources/certificados/templates, gerados por
 * scripts/gerar-templates-certificado.py). Na subida cria os que faltam e, quando o arquivo muda, grava uma versao
 * nova (as anteriores continuam no historico). Quem tiver desativado um modelo de fabrica continua com ele
 * desativado.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TemplatesCertificadoFabrica {

    public static final String PASTA = "certificados/templates/";

    public record Definicao(String chave, String nome, CategoriaCertificado categoria, String descricao,
            OrientacaoCertificado orientacao) {
    }

    private final CertificadoTemplateRepository repository;
    private final CertificadoTemplateVersaoRepository versoes;
    private final ObjectMapper json;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void carregar() {
        for (Definicao d : definicoes()) {
            JsonNode design = design(d.chave());
            String designJson = json.writeValueAsString(design);
            String hash = TemplatesFabrica.sha256(json.writeValueAsString(d) + designJson);
            CertificadoTemplate t = repository.findByChave(d.chave()).orElse(null);
            if (t != null && hash.equals(t.getHashOrigem())) {
                continue;
            }
            if (t == null) {
                t = new CertificadoTemplate();
                t.setChave(d.chave());
                t.setFabrica(true);
                t.setModoEdicao(ModoEdicao.LIVRE);
                t.setVersaoAtual(1);
            } else {
                t.setVersaoAtual(t.getVersaoAtual() + 1);
            }
            t.setNome(d.nome());
            t.setDescricao(d.descricao());
            t.setCategoria(d.categoria());
            t.setOrientacao(d.orientacao());
            t.setDesignJson(designJson);
            t.setHashOrigem(hash);
            t.setMiniaturaVersao(null);
            repository.saveAndFlush(t);
            CertificadoTemplateVersao v = new CertificadoTemplateVersao();
            v.setTemplateId(t.getId());
            v.setVersao(t.getVersaoAtual());
            v.setVersaoFormato(ValidadorDesign.VERSAO);
            v.setDesignJson(designJson);
            versoes.save(v);
            log.info("Modelo de certificado de fabrica carregado: {} (versao {})", d.chave(), t.getVersaoAtual());
        }
    }

    public List<Definicao> definicoes() {
        return json.readValue(ler("templates.json"), new TypeReference<List<Definicao>>() {
        });
    }

    /** Design do modelo, ja conferido pelo validador (um arquivo invalido impede a subida). */
    public JsonNode design(String chave) {
        JsonNode d = json.readTree(ler(chave + ".json"));
        ValidadorDesign.validar(d);
        return d;
    }

    private static String ler(String arquivo) {
        try (InputStream in = new ClassPathResource(PASTA + arquivo).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
