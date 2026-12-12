package com.nexordem.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import com.nexordem.certificado.design.ChromiumCertificados;
import com.nexordem.certificado.design.RenderDesignCertificado;
import com.nexordem.entidade.Arquivo;
import com.nexordem.variaveis.CatalogoVariaveis;
import com.nexordem.variaveis.ContextoVariaveis;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Prova de conceito do editor visual de certificados (fase 5): design de exemplo, previa resolvida com dados de
 * exemplo e PDF no Chromium. O salvamento em modelos vem na fase 6.
 */
@Service
@RequiredArgsConstructor
public class DesignCertificadoService {

    private final RenderDesignCertificado render;
    private final ModeloCertificadoService modelos;
    private final ArquivoService arquivos;
    private final ObjectMapper json;

    public JsonNode exemplo(String nome) {
        modelos.exigirEditorCertificados();
        String arquivo = "classico".equals(nome) ? nome : "classico";
        try (InputStream in = new ClassPathResource("certificados/exemplos/" + arquivo + ".json").getInputStream()) {
            return json.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Design com as variaveis trocadas por dados de exemplo (o editor desenha exatamente isto). */
    public JsonNode previa(JsonNode design, Map<String, String> valores) {
        modelos.exigirEditorCertificados();
        return render.resolver(design, valores(valores));
    }

    /** PDF do design com dados de exemplo; `valores` sobrepoe alguns exemplos (ex.: nome longo para testar). */
    public byte[] pdf(JsonNode design, Map<String, String> valores) {
        modelos.exigirEditorCertificados();
        Map<String, String> v = valores(valores);
        Map<java.util.UUID, ChromiumCertificados.Recurso> cache = new ConcurrentHashMap<>();
        return render.pdf(design, v, id -> cache.computeIfAbsent(id, i -> {
            Arquivo a = modelos.arquivoParaDesign(i);
            return new ChromiumCertificados.Recurso(a.getContentType(), arquivos.conteudo(a));
        }));
    }

    /** Dados de exemplo; os informados trocam so variaveis conhecidas (ate 300 caracteres). */
    private static Map<String, String> valores(Map<String, String> trocas) {
        Map<String, String> v = new java.util.LinkedHashMap<>(CatalogoVariaveis.exemplos(ContextoVariaveis.CERTIFICADO));
        if (trocas != null) {
            trocas.forEach((k, val) -> {
                if (v.containsKey(k) && val != null && val.length() <= 300) {
                    v.put(k, val);
                }
            });
        }
        return v;
    }
}
