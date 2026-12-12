package com.nexordem.certificado.design;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Molduras decorativas de fabrica (resources/certificados/molduras, geradas por scripts/gerar-molduras-certificado.py):
 * SVG com currentColor, uma versao paisagem e uma retrato. Sao arquivos nossos; a cor vem validada (hexadecimal).
 */
public final class Molduras {

    public record Moldura(String chave, String nome) {
    }

    private static final Pattern COR = Pattern.compile("#[0-9a-fA-F]{3,8}");
    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();
    private static volatile List<Moldura> catalogo;

    private Molduras() {
    }

    public static List<Moldura> catalogo() {
        if (catalogo == null) {
            try (InputStream in = new ClassPathResource("certificados/molduras/molduras.json").getInputStream()) {
                catalogo = List.copyOf(new ObjectMapper().readValue(in, new TypeReference<List<Moldura>>() {
                }));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return catalogo;
    }

    public static boolean existe(String chave) {
        return catalogo().stream().anyMatch(m -> m.chave().equals(chave));
    }

    /** SVG da moldura na orientacao e cor pedidas; nulo se nao existir. */
    public static String svg(String chave, String orientacao, String cor) {
        if (!existe(chave) || !("paisagem".equals(orientacao) || "retrato".equals(orientacao))
                || !COR.matcher(cor).matches()) {
            return null;
        }
        String base = CACHE.computeIfAbsent(chave + "-" + orientacao, k -> {
            try (InputStream in = new ClassPathResource("certificados/molduras/" + k + ".svg").getInputStream()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        return base.replace("currentColor", cor);
    }

    /** Referencia do render "moldura:chave:orientacao:cor" (a cor vem como #rrggbb). */
    public static String svgDaReferencia(String ref) {
        String[] p = ref.split(":", 4);
        return p.length == 4 && "moldura".equals(p[0]) ? svg(p[1], p[2], p[3]) : null;
    }
}
