package com.nexordem.certificado;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.helper.W3CDom;
import org.springframework.stereotype.Component;

import com.nexordem.email.TemplateEmail;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.variaveis.MotorVariaveis;
import com.nexordem.pdf.FontesPdf;
import com.openhtmltopdf.outputdevice.helper.ExternalResourceControlPriority;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.MustacheException;

/**
 * Gera o PDF do certificado a partir de um modelo HTML/CSS com variaveis Mustache ({{participante.nome}}).
 * <ul>
 * <li>Os valores sao escapados; so as variaveis brutas geradas pelo sistema (QR code, texto, assinaturas,
 * programacao) entram como HTML.</li>
 * <li>Secoes condicionais funcionam: {{#comissao.nome}}...{{/comissao.nome}} (texto vazio = falso).</li>
 * <li>O PDF nao busca nada de fora: so imagens embutidas (data:) sao aceitas. Isso impede o modelo de acessar
 * enderecos internos.</li>
 * </ul>
 */
@Component
public class TemplateCertificado {

    /** Variaveis cujo valor e HTML gerado pelo sistema. */
    public static final List<String> BRUTAS = List.of("certificado.texto", "certificado.qrcode", "assinaturas",
            "evento.programacao", "unidade.logo", "unidade.logoFundoEscuro", "unidade.simbolo",
            "unidade.logoMonocromatico", "sistema.logo", "evento.parceiros");

    /**
     * Tamanho padrao dos logotipos (o PNG tem ate 1200 px); o CSS do modelo vem depois e pode mudar.
     * Inter fica disponivel para os modelos (fonte embutida no PDF).
     */
    static final String CSS_BASE = "img.logo { max-width: 70mm; max-height: 22mm; }"
            + " img.logo-simbolo { max-width: 22mm; }"
            + " .parceiros img.logo { max-width: 38mm; max-height: 14mm; margin: 0 3mm; vertical-align: middle; }";

    private static final Pattern TRIPLA = Pattern.compile("\\{\\{\\{\\s*([^}]*?)\\s*\\}\\}\\}");
    private static final Pattern E_COMERCIAL = Pattern.compile("\\{\\{&\\s*");

    private final Mustache.Compiler compilador = Mustache.compiler().defaultValue("").escapeHTML(true)
            .emptyStringIsFalse(true);

    /** Para os campos do modelo com fundo: texto puro (sem HTML, sem escape). */
    private final Mustache.Compiler compiladorPuro = Mustache.compiler().defaultValue("").escapeHTML(false)
            .emptyStringIsFalse(true);

    public String puro(String template, Map<String, String> valores) {
        try {
            MotorVariaveis.PreResolvido pre = MotorVariaveis.preResolver(template, valores);
            return compiladorPuro.compile(neutralizar(pre.template())).execute(TemplateEmail.aninhar(pre.valores()))
                    .trim();
        } catch (MustacheException e) {
            throw new NegocioException("MODELO_INVALIDO", "Campo com variável mal escrita: " + e.getMessage());
        }
    }

    public record Layout(String html, String css, String verso, OrientacaoCertificado orientacao) {
    }

    /** Confere a sintaxe ao salvar. */
    public void validar(String template) {
        try {
            compilador.compile(neutralizar(template));
        } catch (MustacheException e) {
            throw new NegocioException("MODELO_INVALIDO", "Modelo com variável mal escrita: " + e.getMessage());
        }
    }

    /** Texto do certificado (configurado no evento): texto puro com variaveis, quebras de linha viram <br/>. */
    public String texto(String template, Map<String, String> valores) {
        return executar(template, valores, Map.of()).trim().replace("\r\n", "\n").replace("\n", "<br/>");
    }

    /** HTML completo da folha (frente e, se pedido, verso). */
    public String html(Layout layout, Map<String, String> valores, Map<String, String> brutos, boolean comVerso) {
        String frente = executar(layout.html(), valores, brutos);
        String verso = comVerso && layout.verso() != null && !layout.verso().isBlank()
                ? "<div style=\"page-break-before: always;\">" + executar(layout.verso(), valores, brutos) + "</div>"
                : "";
        String pagina = layout.orientacao() == OrientacaoCertificado.RETRATO ? "A4 portrait" : "A4 landscape";
        return "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"/><style>@page { size: " + pagina
                + "; margin: 0; } html, body { margin: 0; padding: 0; } " + CSS_BASE + "</style><style>"
                + (layout.css() == null ? "" : layout.css()) + "</style></head><body>" + frente + verso
                + "</body></html>";
    }

    public byte[] pdf(Layout layout, Map<String, String> valores, Map<String, String> brutos, boolean comVerso) {
        String html = html(layout, valores, brutos, comVerso);
        org.w3c.dom.Document doc = new W3CDom().fromJsoup(Jsoup.parse(html));
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder b = new PdfRendererBuilder();
            b.useFastMode();
            FontesPdf.registrar(b);
            b.useExternalResourceAccessControl(TemplateCertificado::permitido,
                    ExternalResourceControlPriority.RUN_BEFORE_RESOLVING_URI);
            b.useExternalResourceAccessControl(TemplateCertificado::permitido,
                    ExternalResourceControlPriority.RUN_AFTER_RESOLVING_URI);
            b.withW3cDocument(doc, "about:blank");
            b.toStream(out);
            b.run();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (RuntimeException e) {
            throw new NegocioException("CERTIFICADO_PDF", "Não foi possível gerar o PDF com este modelo: "
                    + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    private static boolean permitido(String uri, Object tipo) {
        return uri != null && uri.startsWith("data:");
    }

    private String executar(String template, Map<String, String> valores, Map<String, String> brutos) {
        MotorVariaveis.PreResolvido pre = MotorVariaveis.preResolver(template, valores);
        valores = pre.valores();
        String t = neutralizar(pre.template());
        Map<String, String> marcas = new LinkedHashMap<>();
        int n = 0;
        for (String nome : BRUTAS) {
            String marca = "NEXRAWCERT" + (n++) + "X";
            Matcher m = Pattern.compile("\\{\\{\\s*" + Pattern.quote(nome) + "\\s*\\}\\}").matcher(t);
            if (m.find()) {
                t = m.replaceAll(marca);
                marcas.put(marca, brutos.getOrDefault(nome, ""));
            }
        }
        String html;
        try {
            html = compilador.compile(t).execute(TemplateEmail.aninhar(valores));
        } catch (MustacheException e) {
            throw new NegocioException("MODELO_INVALIDO", "Modelo com variável mal escrita: " + e.getMessage());
        }
        for (var e : marcas.entrySet()) {
            html = html.replace(e.getKey(), e.getValue());
        }
        return html;
    }

    private static String neutralizar(String template) {
        String t = template == null ? "" : template;
        t = TRIPLA.matcher(t).replaceAll("{{$1}}");
        t = MotorVariaveis.VARIAVEL.matcher(t).replaceAll("{{$1}}");
        return E_COMERCIAL.matcher(t).replaceAll("{{");
    }
}
