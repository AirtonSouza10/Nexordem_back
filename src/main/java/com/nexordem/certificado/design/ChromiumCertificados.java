package com.nexordem.certificado.design;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.Margin;
import com.nexordem.exceptions.NegocioException;

import jakarta.annotation.PreDestroy;

/**
 * Chromium headless (Playwright Java) que transforma o design do certificado em PDF, com a mesma funcao de render
 * do editor (resources/certificados/render/render-certificado.js, gerado pelo front).
 * <ul>
 * <li>Um navegador por trabalhador, ate {@code certificado.chromium.paginas} trabalhadores em paralelo. Cada um
 * carrega a pagina base uma vez e e reaproveitado no lote (fontes ja carregadas ficam no cache do navegador).</li>
 * <li>A pagina so enxerga a origem falsa https://nexordem.local, atendida aqui mesmo: fontes do catalogo e os
 * arquivos que o backend liberou para aquele certificado. Qualquer outro endereco e bloqueado.</li>
 * <li>Os navegadores fecham depois de alguns minutos sem uso.</li>
 * </ul>
 * Playwright Java nao e thread-safe: cada trabalhador e usado por uma thread de cada vez (fila de livres).
 */
@Component
public class ChromiumCertificados {

    /** Arquivo liberado para o render de um certificado. */
    public record Recurso(String contentType, byte[] conteudo) {
    }

    public static final String ORIGEM = "https://nexordem.local";

    private static final Logger log = LoggerFactory.getLogger(ChromiumCertificados.class);
    private static final long OCIOSO_MS = TimeUnit.MINUTES.toMillis(5);

    private final String caminhoConfigurado;
    private final int maximo;
    private final LinkedBlockingQueue<Trabalhador> livres = new LinkedBlockingQueue<>();
    private final List<Trabalhador> todos = new ArrayList<>();
    private final AtomicInteger criados = new AtomicInteger();
    private volatile String htmlBase;
    private volatile long ultimoUso;

    public ChromiumCertificados(@Value("${certificado.chromium.caminho:}") String caminho,
            @Value("${certificado.chromium.paginas:2}") int maximo) {
        this.caminhoConfigurado = caminho;
        this.maximo = Math.max(1, maximo);
    }

    /** PDF (todas as paginas do design) com o design ja resolvido (variaveis trocadas, QR code pronto). */
    public byte[] pdf(String designJson, double larguraMm, double alturaMm, Function<String, Recurso> recursos) {
        return usar(t -> t.pdf(designJson, larguraMm, alturaMm, recursos));
    }

    /**
     * Imagem da primeira pagina como aparece na tela (o mesmo desenho do editor), em PNG. Serve para conferir
     * que o PDF sai igual ao que se ve no editor.
     */
    public byte[] png(String designJson, double larguraMm, double alturaMm,
            Function<String, Recurso> recursos) {
        return usar(t -> t.png(designJson, larguraMm, alturaMm, recursos));
    }

    /** Ha um Chromium utilizavel nesta maquina? (testes pulam quando nao ha). */
    public boolean disponivel() {
        try {
            usar(t -> Boolean.TRUE);
            return true;
        } catch (RuntimeException e) {
            log.warn("Chromium indisponível para certificados: {}", e.getMessage());
            return false;
        }
    }

    private <T> T usar(Function<Trabalhador, T> acao) {
        Trabalhador t = obter();
        boolean ok = false;
        try {
            T r = acao.apply(t);
            ok = true;
            return r;
        } finally {
            ultimoUso = System.currentTimeMillis();
            if (ok) {
                livres.offer(t);
            } else {
                descartar(t);
            }
        }
    }

    private Trabalhador obter() {
        Trabalhador t = livres.poll();
        if (t != null) {
            return t;
        }
        if (criados.incrementAndGet() <= maximo) {
            try {
                Trabalhador novo = new Trabalhador(executavel(), htmlBase());
                synchronized (todos) {
                    todos.add(novo);
                }
                return novo;
            } catch (RuntimeException e) {
                criados.decrementAndGet();
                throw new NegocioException("CHROMIUM_INDISPONIVEL",
                        "O gerador de certificados (Chromium) não está disponível: " + e.getMessage());
            }
        }
        criados.decrementAndGet();
        try {
            t = livres.poll(120, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NegocioException("CHROMIUM_OCUPADO", "Geração interrompida.");
        }
        if (t == null) {
            throw new NegocioException("CHROMIUM_OCUPADO", "O gerador de certificados está ocupado. Tente de novo.");
        }
        return t;
    }

    private void descartar(Trabalhador t) {
        synchronized (todos) {
            todos.remove(t);
        }
        criados.decrementAndGet();
        t.fechar();
    }

    /** Fecha os navegadores parados ha mais de 5 minutos (liberam memoria; reabrem na proxima geracao). */
    @Scheduled(fixedDelay = 60_000)
    public void fecharOciosos() {
        if (ultimoUso == 0 || System.currentTimeMillis() - ultimoUso < OCIOSO_MS) {
            return;
        }
        Trabalhador t;
        while ((t = livres.poll()) != null) {
            descartar(t);
        }
    }

    @PreDestroy
    public void fechar() {
        List<Trabalhador> copia;
        synchronized (todos) {
            copia = new ArrayList<>(todos);
            todos.clear();
        }
        livres.clear();
        copia.forEach(Trabalhador::fechar);
        criados.set(0);
    }

    /** Caminho configurado ou o headless shell instalado junto com o Playwright (imagem com /opt/pw-browsers). */
    Path executavel() {
        if (caminhoConfigurado != null && !caminhoConfigurado.isBlank()) {
            return Path.of(caminhoConfigurado);
        }
        String base = System.getenv().getOrDefault("PLAYWRIGHT_BROWSERS_PATH", "/opt/pw-browsers");
        Path pasta = Path.of(base);
        if (!Files.isDirectory(pasta)) {
            return null;
        }
        try (Stream<Path> s = Files.list(pasta)) {
            return s.filter(p -> p.getFileName().toString().startsWith("chromium_headless_shell-"))
                    .map(p -> p.resolve("chrome-headless-shell-linux64/chrome-headless-shell"))
                    .filter(Files::isExecutable).sorted().reduce((a, b) -> b).orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private String htmlBase() {
        if (htmlBase == null) {
            try (InputStream in = new ClassPathResource("certificados/render/render-certificado.js").getInputStream()) {
                String js = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                htmlBase = "<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"><style>"
                        + "html,body{margin:0;padding:0;background:transparent}</style></head>"
                        + "<body><div id=\"raiz\"></div><script>" + js.replace("</script", "<\\/script")
                        + "</script></body></html>";
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return htmlBase;
    }

    /** Um Playwright + Chromium + pagina base. */
    static final class Trabalhador {
        private final Playwright playwright;
        private final Browser navegador;
        private final Page pagina;
        private Function<String, Recurso> recursos = r -> null;

        Trabalhador(Path executavel, String html) {
            Playwright.CreateOptions co = new Playwright.CreateOptions();
            if (executavel != null) {
                co.setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"));
            }
            playwright = Playwright.create(co);
            try {
                BrowserType.LaunchOptions lo = new BrowserType.LaunchOptions()
                        .setArgs(List.of("--font-render-hinting=none", "--disable-gpu", "--disable-dev-shm-usage"));
                if (executavel != null) {
                    lo.setExecutablePath(executavel);
                }
                navegador = playwright.chromium().launch(lo);
                BrowserContext ctx = navegador.newContext(new Browser.NewContextOptions().setLocale("pt-BR")
                        .setServiceWorkers(com.microsoft.playwright.options.ServiceWorkerPolicy.BLOCK));
                ctx.route("**/*", r -> atender(r, html));
                pagina = ctx.newPage();
                pagina.setDefaultTimeout(30_000);
                pagina.navigate(ORIGEM + "/");
            } catch (RuntimeException e) {
                playwright.close();
                throw e;
            }
        }

        private void atender(Route r, String html) {
            String url = r.request().url();
            if (!url.startsWith(ORIGEM + "/")) {
                r.abort("blockedbyclient");
                return;
            }
            String caminho = url.substring(ORIGEM.length());
            if ("/".equals(caminho)) {
                r.fulfill(new Route.FulfillOptions().setStatus(200).setContentType("text/html; charset=utf-8")
                        .setBody(html));
                return;
            }
            byte[] corpo = null;
            String tipo = null;
            if (caminho.startsWith("/fontes/")) {
                corpo = FontesCertificado.conteudo(caminho.substring("/fontes/".length()));
                tipo = "font/woff2";
            } else if (caminho.startsWith("/recursos/")) {
                Recurso rec;
                try {
                    rec = recursos.apply(URLDecoder.decode(caminho.substring("/recursos/".length()),
                            StandardCharsets.UTF_8));
                } catch (RuntimeException e) {
                    log.debug("Recurso do certificado indisponível: {}", e.getMessage());
                    rec = null;
                }
                if (rec != null) {
                    corpo = rec.conteudo();
                    tipo = rec.contentType();
                }
            }
            if (corpo == null) {
                r.fulfill(new Route.FulfillOptions().setStatus(404));
                return;
            }
            r.fulfill(new Route.FulfillOptions().setStatus(200).setContentType(tipo).setBodyBytes(corpo)
                    .setHeaders(Map.of("Cache-Control", "max-age=3600")));
        }

        private void desenhar(String json, Function<String, Recurso> rec) {
            this.recursos = rec == null ? r -> null : rec;
            pagina.evaluate("j => NexCertificado.renderizar(j)", json);
        }

        byte[] pdf(String json, double largura, double altura, Function<String, Recurso> rec) {
            desenhar(json, rec);
            return pagina.pdf(new Page.PdfOptions().setWidth(mm(largura)).setHeight(mm(altura))
                    .setPrintBackground(true).setMargin(new Margin().setTop("0").setRight("0").setBottom("0")
                            .setLeft("0")));
        }

        byte[] png(String json, double largura, double altura, Function<String, Recurso> rec) {
            int w = (int) Math.round(largura * 96 / 25.4);
            int h = (int) Math.round(altura * 96 / 25.4);
            pagina.setViewportSize(w, h);
            try {
                desenhar(json, rec);
                pagina.evaluate("() => document.fonts.ready");
                return pagina.locator(".nx-cert-pagina").first().screenshot(new com.microsoft.playwright.Locator
                        .ScreenshotOptions().setScale(com.microsoft.playwright.options.ScreenshotScale.DEVICE)
                        .setAnimations(com.microsoft.playwright.options.ScreenshotAnimations.DISABLED));
            } finally {
                pagina.setViewportSize(1280, 720);
            }
        }

        private static String mm(double v) {
            return String.format(java.util.Locale.ROOT, "%.3fmm", v);
        }

        void fechar() {
            try {
                playwright.close();
            } catch (RuntimeException e) {
                log.debug("Erro ao fechar Chromium: {}", e.getMessage());
            }
        }
    }
}
