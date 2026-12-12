package com.nexordem.certificado.design;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.io.ClassPathResource;

/**
 * Fontes embutidas do editor de certificados (resources/certificados/fontes, SIL OFL; licencas ao lado dos
 * arquivos). A mesma lista existe no front (design-certificado.ts, FONTES_CERTIFICADO).
 */
public final class FontesCertificado {

    public static final Set<String> FAMILIAS = Set.of("Playfair Display", "EB Garamond", "Great Vibes", "Montserrat",
            "Inter");

    public static final List<String> ARQUIVOS = List.of(
            "EBGaramond-400-italic.woff2", "EBGaramond-400-normal.woff2", "EBGaramond-600-normal.woff2",
            "GreatVibes-400-normal.woff2", "Inter-400-italic.woff2", "Inter-400-normal.woff2",
            "Inter-600-normal.woff2", "Inter-700-normal.woff2", "Montserrat-400-italic.woff2",
            "Montserrat-400-normal.woff2", "Montserrat-500-normal.woff2", "Montserrat-600-normal.woff2",
            "Montserrat-700-normal.woff2", "PlayfairDisplay-400-italic.woff2", "PlayfairDisplay-400-normal.woff2",
            "PlayfairDisplay-700-italic.woff2", "PlayfairDisplay-700-normal.woff2");

    private static final Map<String, byte[]> CACHE = new ConcurrentHashMap<>();

    private FontesCertificado() {
    }

    /** Conteudo da fonte (lido uma vez e guardado em memoria); nulo se nao for uma das fontes do catalogo. */
    public static byte[] conteudo(String arquivo) {
        if (!ARQUIVOS.contains(arquivo)) {
            return null;
        }
        return CACHE.computeIfAbsent(arquivo, a -> {
            try (InputStream in = new ClassPathResource("certificados/fontes/" + a).getInputStream()) {
                return in.readAllBytes();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }
}
