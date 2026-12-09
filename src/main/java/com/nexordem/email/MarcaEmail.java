package com.nexordem.email;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.nexordem.dto.LogotipoEfetivoDTO;
import com.nexordem.enumerator.OrigemLogotipo;
import com.nexordem.enumerator.VarianteLogotipo;
import com.nexordem.logotipo.LogotiposImpressao;
import com.nexordem.service.ArquivoService;
import com.nexordem.service.LogotipoService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Logotipo e nome da unidade no cabecalho e no rodape dos e-mails.
 * <p>
 * O logo vai como imagem hospedada (URL absoluta da API, PNG: clientes de e-mail nao mostram SVG). Com
 * {@code api.email.logo-inline=true}, na hora do envio a imagem e anexada a mensagem (Content-ID) e o endereco
 * vira {@code cid:logo-unidade}: aparece mesmo quando o cliente bloqueia imagens externas, mas a mensagem fica maior.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MarcaEmail {

    /** Content-ID do logotipo anexado. */
    public static final String CID_LOGO = "logo-unidade";
    /** Atributo que marca as imagens de logotipo no HTML (para trocar pelo anexo no envio). */
    public static final String ATRIBUTO = "data-nx-logo";
    /** Caminho publico do PNG do Nexordem (logotipo quando o cliente nao tem um). */
    public static final String CAMINHO_NEXORDEM = "/api/v1/publico/marca/nexordem.png";

    /** Altura do logo no cabecalho (px); a largura segue a proporcao, ate o maximo. */
    static final int ALTURA = 48;
    static final int LARGURA_MAXIMA = 220;

    private static final Pattern ARQUIVO = Pattern.compile("/api/v1/publico/arquivos/([0-9a-fA-F-]{36})");

    /** Dados do cabecalho/rodape. logoUrl absoluta; largura/altura em px para o atributo da imagem. */
    public record Marca(String unidadeNome, String logoUrl, int largura, int altura, String alt) {

        /** Tag img compativel com clientes de e-mail (Outlook usa o atributo width). */
        public String img() {
            return "<img " + ATRIBUTO + "=\"1\" src=\"" + HtmlUtils.htmlEscape(logoUrl) + "\" width=\"" + largura
                    + "\" height=\"" + altura + "\" alt=\"" + HtmlUtils.htmlEscape(alt, "UTF-8")
                    + "\" style=\"display:block;border:0;outline:none;text-decoration:none;height:" + altura
                    + "px;width:" + largura + "px;max-width:100%;\">";
        }
    }

    private final LogotipoService logotipos;
    private final LogotiposImpressao impressao;
    private final ArquivoService arquivos;

    @Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    @Value("${api.email.logo-inline:false}")
    private boolean logoInline;

    /** Marca da unidade (nula = logotipos gerais do cliente), com o fallback ate o Nexordem. */
    public Marca daUnidade(Long unidadeId, String unidadeNome) {
        LogotipoEfetivoDTO e = logotipos.efetivo(unidadeId, VarianteLogotipo.PRINCIPAL);
        boolean doCliente = e.origem() != OrigemLogotipo.NEXORDEM && e.pngUrl() != null;
        String url = base() + (doCliente ? e.pngUrl() : CAMINHO_NEXORDEM);
        double proporcao = doCliente && e.larguraPx() != null && e.alturaPx() != null && e.alturaPx() > 0
                ? e.larguraPx() / (double) e.alturaPx()
                : 598 / 168.0;
        int altura = ALTURA;
        int largura = (int) Math.round(altura * proporcao);
        if (largura > LARGURA_MAXIMA) {
            largura = LARGURA_MAXIMA;
            altura = Math.max(16, (int) Math.round(largura / proporcao));
        }
        String alt = doCliente ? "Logotipo da " + (unidadeNome == null ? e.nome() : unidadeNome) : "Nexordem";
        return new Marca(unidadeNome, url, largura, altura, alt);
    }

    public boolean logoInline() {
        return logoInline;
    }

    /** Logo para anexar: troca o endereco do logotipo pelo Content-ID. Vazio se nao houver logo no HTML. */
    public record LogoInline(String corpo, byte[] png) {
    }

    public Optional<LogoInline> paraAnexo(String corpo) {
        if (!logoInline || corpo == null || !corpo.contains(ATRIBUTO)) {
            return Optional.empty();
        }
        Element img = Jsoup.parse(corpo).selectFirst("img[" + ATRIBUTO + "]");
        if (img == null) {
            return Optional.empty();
        }
        String src = img.attr("src");
        try {
            byte[] png;
            if (src.endsWith(CAMINHO_NEXORDEM)) {
                png = impressao.nexordem(VarianteLogotipo.PRINCIPAL).png();
            } else {
                Matcher m = ARQUIVO.matcher(src);
                if (!m.find()) {
                    return Optional.empty();
                }
                png = arquivos.conteudo(arquivos.buscar(UUID.fromString(m.group(1))));
            }
            return Optional.of(new LogoInline(corpo.replace(HtmlUtils.htmlEscape(src), "cid:" + CID_LOGO)
                    .replace(src, "cid:" + CID_LOGO), png));
        } catch (RuntimeException e) {
            // sem o anexo o e-mail segue com a imagem por URL
            log.warn("Logotipo do e-mail nao anexado: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private String base() {
        return apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
    }
}
