package com.nexordem.certificado.design;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import com.nexordem.certificado.ContextoCertificado;
import com.nexordem.certificado.TemplateCertificado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.service.QrCodeService;
import com.nexordem.variaveis.CatalogoVariaveis;
import com.nexordem.variaveis.ContextoVariaveis;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Medicao do lote (fase 5): certificado do editor visual (Chromium) x gerador atual (OpenHTMLtoPDF, modelo HTML
 * "Classico" do sistema). Roda so com -Dbench=true; o modelo atual vem de -Dbench.modelo=arquivo.json
 * ({"html","css"}). Resultado em target/bench-certificados.txt.
 */
@EnabledIfSystemProperty(named = "bench", matches = "true")
class BenchCertificadosTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final StringBuilder saida = new StringBuilder();

    @Test
    void medirLotes() throws Exception {
        JsonNode design = RenderDesignCertificadoTest.exemplo();
        // aquece (abre os navegadores, carrega fontes) antes de medir
        for (int paginas : new int[] { 1, 2, 4 }) {
            ChromiumCertificados c = new ChromiumCertificados("", paginas);
            RenderDesignCertificado r = new RenderDesignCertificado(c, JSON);
            try {
                lote(r, design, 8, paginas);
                for (int n : new int[] { 300, 500 }) {
                    if (paginas > 1 && n == 300) {
                        continue;
                    }
                    long ms = lote(r, design, n, paginas);
                    linha("Editor visual (Chromium), " + paginas + " navegador(es)", n, ms);
                }
                if (paginas == 1) {
                    long ms = lote(r, comFundoPdf(design), 500, 1);
                    linha("Editor visual + fundo PDF vetorial, 1 navegador", 500, ms);
                }
            } finally {
                c.fechar();
            }
        }
        String modelo = System.getProperty("bench.modelo");
        if (modelo != null) {
            JsonNode m = JSON.readTree(Files.readString(Path.of(modelo)));
            TemplateCertificado t = new TemplateCertificado();
            QrCodeService qr = new QrCodeService();
            var layout = new TemplateCertificado.Layout(m.path("html").asString(), m.path("css").asString(), null,
                    OrientacaoCertificado.PAISAGEM);
            atual(t, qr, layout, 8);
            for (int n : new int[] { 300, 500 }) {
                long ms = atual(t, qr, layout, n);
                linha("Gerador atual (OpenHTMLtoPDF, modelo HTML Classico)", n, ms);
            }
        }
        Files.writeString(Path.of("target/bench-certificados.txt"), saida.toString());
        System.out.println(saida);
    }

    private static final java.util.UUID FUNDO = java.util.UUID.randomUUID();
    private static byte[] fundoPdf;

    private static JsonNode comFundoPdf(JsonNode design) throws Exception {
        fundoPdf = RenderDesignCertificadoTest.fundoVetorial();
        tools.jackson.databind.node.ObjectNode d = (tools.jackson.databind.node.ObjectNode) design.deepCopy();
        ((tools.jackson.databind.node.ObjectNode) d.path("paginas").get(0)).set("fundo",
                JSON.createObjectNode().put("tipo", "pdf").put("arquivo", "arquivo:" + FUNDO));
        return d;
    }

    private static long lote(RenderDesignCertificado r, JsonNode design, int n, int paralelos) throws Exception {
        ExecutorService ex = Executors.newFixedThreadPool(paralelos);
        try {
            long ini = System.nanoTime();
            List<Future<byte[]>> fs = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Map<String, String> v = valores(i);
                fs.add(ex.submit(() -> r.pdf(design, new DadosDesign(v, RenderDesignCertificadoTest.ASSINATURAS, null,
                        List.of(), List.of(),
                        id -> id.equals(FUNDO) ? new ChromiumCertificados.Recurso("application/pdf", fundoPdf) : null))));
            }
            long bytes = 0;
            for (Future<byte[]> f : fs) {
                bytes += f.get().length;
            }
            if (bytes == 0) {
                throw new IllegalStateException();
            }
            return (System.nanoTime() - ini) / 1_000_000;
        } finally {
            ex.shutdown();
        }
    }

    private static long atual(TemplateCertificado t, QrCodeService qr, TemplateCertificado.Layout layout, int n) {
        long ini = System.nanoTime();
        for (int i = 0; i < n; i++) {
            Map<String, String> v = valores(i);
            Map<String, String> brutos = new HashMap<>();
            brutos.put("certificado.texto", t.texto(ContextoCertificado.TEXTO_PARTICIPANTE, v));
            brutos.put("certificado.qrcode", "<img class=\"qrcode\" src=\"data:image/png;base64,"
                    + Base64.getEncoder().encodeToString(qr.png(v.get("certificado.urlValidacao"), 300)) + "\"/>");
            brutos.put("assinaturas", "");
            t.pdf(layout, v, brutos, false);
        }
        return (System.nanoTime() - ini) / 1_000_000;
    }

    private static Map<String, String> valores(int i) {
        Map<String, String> v = new HashMap<>(CatalogoVariaveis.exemplos(ContextoVariaveis.CERTIFICADO));
        v.put("participante.nome", (i % 7 == 0 ? "Maria Aparecida dos Santos Vasconcelos de Albuquerque " : "Ana ")
                + "Participante " + i);
        v.put("certificado.codigo", "COD-" + i);
        v.put("certificado.urlValidacao", "https://exemplo/validar/COD-" + i);
        return v;
    }

    private void linha(String nome, int n, long ms) {
        saida.append(String.format(Locale.ROOT, "%-58s %4d certificados: %6.1f s (%5.1f ms/certificado)%n", nome, n,
                ms / 1000.0, (double) ms / n));
    }
}
