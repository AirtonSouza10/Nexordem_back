package com.nexordem.pdf;

import java.io.IOException;
import java.io.UncheckedIOException;

import org.springframework.core.io.ClassPathResource;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

/**
 * Fontes da identidade visual embutidas nos PDFs gerados de HTML (certificados, lista de presenca).
 * Inter (SIL OFL, ver resources/fontes/Inter-OFL.txt), subconjunto latino: cobre o portugues.
 * Use no CSS: font-family: Inter, sans-serif.
 */
public final class FontesPdf {

    public static final String INTER = "Inter";

    private FontesPdf() {
    }

    public static void registrar(PdfRendererBuilder b) {
        fonte(b, "fontes/Inter-400-normal.ttf", 400, FontStyle.NORMAL);
        fonte(b, "fontes/Inter-600-normal.ttf", 600, FontStyle.NORMAL);
        fonte(b, "fontes/Inter-700-normal.ttf", 700, FontStyle.NORMAL);
        fonte(b, "fontes/Inter-400-italic.ttf", 400, FontStyle.ITALIC);
    }

    private static void fonte(PdfRendererBuilder b, String caminho, int peso, FontStyle estilo) {
        b.useFont(() -> {
            try {
                return new ClassPathResource(caminho).getInputStream();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, INTER, peso, estilo, true);
    }
}
