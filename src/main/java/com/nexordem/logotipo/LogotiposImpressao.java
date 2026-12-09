package com.nexordem.logotipo;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Base64;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.nexordem.enumerator.VarianteLogotipo;
import com.nexordem.service.ArquivoService;
import com.nexordem.service.LogotipoService;
import com.nexordem.service.LogotipoService.FonteImpressao;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Logotipos prontos para PDF (certificados, lista de presenca) e e-mail: PNG reduzido a uma largura boa para
 * impressao, com o fallback unidade -> superior -> cliente -> Nexordem ja aplicado.
 * <p>
 * Os arquivos de logotipo nunca mudam (trocar o logo cria outro arquivo), entao o PNG pronto fica em cache pelo id
 * do arquivo. Os do Nexordem sao gerados uma vez a partir dos SVGs oficiais em {@code resources/marca}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LogotiposImpressao {

    /** ~380 dpi num logo de 8 cm: nitido na impressao sem pesar no PDF. */
    public static final int LARGURA_MAXIMA = 1200;
    private static final int MAXIMO_EM_CACHE = 64;

    /** Chaves usadas nas variaveis do modelo HTML e no campo "Logotipo" do editor visual. */
    public static final String UNIDADE_LOGO = "unidade.logo";
    public static final String UNIDADE_LOGO_FUNDO_ESCURO = "unidade.logoFundoEscuro";
    public static final String UNIDADE_SIMBOLO = "unidade.simbolo";
    public static final String UNIDADE_LOGO_MONOCROMATICO = "unidade.logoMonocromatico";
    public static final String SISTEMA_LOGO = "sistema.logo";
    public static final String EVENTO_PARCEIROS = "evento.parceiros";
    /** Um parceiro especifico: "parceiro:ID". */
    public static final String PREFIXO_PARCEIRO = "parceiro:";

    public static final Map<String, VarianteLogotipo> VARIANTE_DA_CHAVE = Map.of(UNIDADE_LOGO,
            VarianteLogotipo.PRINCIPAL, UNIDADE_LOGO_FUNDO_ESCURO, VarianteLogotipo.FUNDO_ESCURO, UNIDADE_SIMBOLO,
            VarianteLogotipo.SIMBOLO, UNIDADE_LOGO_MONOCROMATICO, VarianteLogotipo.MONOCROMATICO);

    private static final Map<VarianteLogotipo, String> SVG_NEXORDEM = Map.of(VarianteLogotipo.PRINCIPAL,
            "marca/nexordem-horizontal-colorido.svg", VarianteLogotipo.FUNDO_ESCURO,
            "marca/nexordem-horizontal-branco.svg", VarianteLogotipo.SIMBOLO, "marca/nexordem-simbolo-colorido.svg",
            VarianteLogotipo.MONOCROMATICO, "marca/nexordem-horizontal-mono-preto.svg");

    /** PNG pronto. doCliente = false quando e o logotipo fixo do Nexordem. */
    public record Imagem(byte[] png, int largura, int altura, String nome, boolean doCliente) {

        public String dataUri() {
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
        }

        /** Tag img para o modelo HTML; o tamanho vem do CSS do modelo (classe "logo"). */
        public String tag(String classe) {
            return "<img class=\"logo " + classe + "\" src=\"" + dataUri() + "\" alt=\""
                    + HtmlUtils.htmlEscape(textoAlternativo(), "UTF-8") + "\"/>";
        }

        /** Texto alternativo padrao: "Logotipo da {unidade}" para logos do cliente. */
        public String textoAlternativo() {
            if (!doCliente) {
                return nome == null ? "Nexordem" : nome;
            }
            return nome == null ? "Logotipo da instituição" : "Logotipo da " + nome;
        }
    }

    /** Logotipos de uma unidade. */
    public record Conjunto(String unidadeNome, Map<VarianteLogotipo, Imagem> variantes, Map<Long, Imagem> parceiros,
            Imagem sistema) {

        public Imagem variante(VarianteLogotipo v) {
            return variantes.get(v);
        }

        /** Para impressao em preto: o monocromatico do cliente; sem ele, a versao principal do cliente. */
        public Imagem paraImpressaoMonocromatica() {
            Imagem mono = variante(VarianteLogotipo.MONOCROMATICO);
            Imagem principal = variante(VarianteLogotipo.PRINCIPAL);
            return mono.doCliente() || !principal.doCliente() ? mono : principal;
        }

        /** Imagem de uma chave (unidade.logo, sistema.logo, parceiro:ID...); nulo se nao existir. */
        public Imagem porChave(String chave) {
            if (chave == null) {
                return null;
            }
            if (SISTEMA_LOGO.equals(chave)) {
                return sistema;
            }
            if (chave.startsWith(PREFIXO_PARCEIRO)) {
                try {
                    return parceiros.get(Long.parseLong(chave.substring(PREFIXO_PARCEIRO.length())));
                } catch (NumberFormatException e) {
                    return null;
                }
            }
            VarianteLogotipo v = VARIANTE_DA_CHAVE.get(chave);
            return v == null ? null : variante(v);
        }

        public List<Imagem> listaParceiros() {
            return List.copyOf(parceiros.values());
        }

        /** Tags img das variaveis brutas do modelo HTML. */
        public Map<String, String> tagsHtml() {
            Map<String, String> m = new LinkedHashMap<>();
            m.put(UNIDADE_LOGO, variante(VarianteLogotipo.PRINCIPAL).tag("logo-unidade"));
            m.put(UNIDADE_LOGO_FUNDO_ESCURO, variante(VarianteLogotipo.FUNDO_ESCURO).tag("logo-unidade-escuro"));
            m.put(UNIDADE_SIMBOLO, variante(VarianteLogotipo.SIMBOLO).tag("logo-simbolo"));
            m.put(UNIDADE_LOGO_MONOCROMATICO, variante(VarianteLogotipo.MONOCROMATICO).tag("logo-mono"));
            m.put(SISTEMA_LOGO, sistema.tag("logo-sistema"));
            StringBuilder sb = new StringBuilder();
            if (!parceiros.isEmpty()) {
                sb.append("<div class=\"parceiros\">");
                parceiros.values().forEach(p -> sb.append(p.tag("logo-parceiro")));
                sb.append("</div>");
            }
            m.put(EVENTO_PARCEIROS, sb.toString());
            return m;
        }
    }

    private final LogotipoService logotipos;
    private final ArquivoService arquivos;
    private final RenderizadorLogotipo renderizador;

    private final Map<UUID, Imagem> cache = new ConcurrentHashMap<>();
    private final Map<VarianteLogotipo, Imagem> nexordem = new ConcurrentHashMap<>();

    /** Logotipos de uma unidade (nulo = so os gerais do cliente). */
    public Conjunto da(Long unidadeId) {
        LogotipoService.ParaImpressao p = logotipos.paraImpressao(unidadeId);
        Map<VarianteLogotipo, Imagem> variantes = new EnumMap<>(VarianteLogotipo.class);
        for (VarianteLogotipo v : SVG_NEXORDEM.keySet()) {
            FonteImpressao f = p.variantes().get(v);
            Imagem img = f == null ? null : doCliente(f);
            variantes.put(v, img != null ? img : nexordem(v));
        }
        Map<Long, Imagem> parceiros = new LinkedHashMap<>();
        for (FonteImpressao f : p.parceiros()) {
            Imagem img = doCliente(f);
            if (img != null) {
                parceiros.put(f.logotipoId(), img);
            }
        }
        return new Conjunto(p.unidadeNome(), variantes, parceiros, nexordem(VarianteLogotipo.PRINCIPAL));
    }

    /** Logotipo fixo do Nexordem numa variante. */
    public Imagem nexordem(VarianteLogotipo v) {
        return nexordem.computeIfAbsent(v == VarianteLogotipo.PARCEIRO ? VarianteLogotipo.PRINCIPAL : v, x -> {
            try (InputStream in = new ClassPathResource(SVG_NEXORDEM.get(x)).getInputStream()) {
                RenderizadorLogotipo.Imagem png = renderizador.svgParaPng(in.readAllBytes());
                return reduzir(png.png(), "Nexordem", false);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /** Nulo se o arquivo nao puder ser lido (o PDF sai com o logotipo do Nexordem, sem falhar a emissao). */
    private Imagem doCliente(FonteImpressao f) {
        Imagem img = cache.get(f.arquivoId());
        if (img != null) {
            return new Imagem(img.png(), img.largura(), img.altura(), f.nome(), true);
        }
        try {
            img = reduzir(arquivos.conteudo(f.chave()), f.nome(), true);
        } catch (RuntimeException e) {
            log.warn("Logotipo {} ilegivel para impressao: {}", f.logotipoId(), e.getMessage());
            return null;
        }
        if (cache.size() >= MAXIMO_EM_CACHE) {
            cache.clear();
        }
        cache.put(f.arquivoId(), img);
        return img;
    }

    private Imagem reduzir(byte[] conteudo, String nome, boolean doCliente) {
        BufferedImage img;
        try {
            img = ImageIO.read(new ByteArrayInputStream(conteudo));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Objects.requireNonNull(img, "formato de imagem nao suportado");
        if (img.getWidth() > LARGURA_MAXIMA) {
            int altura = Math.max(1, Math.round(img.getHeight() * (LARGURA_MAXIMA / (float) img.getWidth())));
            BufferedImage menor = new BufferedImage(LARGURA_MAXIMA, altura, BufferedImage.TYPE_INT_ARGB);
            var g = menor.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(img, 0, 0, LARGURA_MAXIMA, altura, null);
            g.dispose();
            img = menor;
        }
        return new Imagem(renderizador.paraPng(img), img.getWidth(), img.getHeight(), nome, doCliente);
    }

    /** Lista de chaves validas para o campo "Logotipo" (as de parceiro dependem da unidade). */
    public static final List<String> CHAVES_FIXAS = List.of(UNIDADE_LOGO, UNIDADE_LOGO_FUNDO_ESCURO,
            UNIDADE_SIMBOLO, UNIDADE_LOGO_MONOCROMATICO, SISTEMA_LOGO, EVENTO_PARCEIROS);

    public static boolean chaveValida(String chave) {
        return chave != null && (CHAVES_FIXAS.contains(chave) || chave.matches("parceiro:\\d{1,18}"));
    }
}
