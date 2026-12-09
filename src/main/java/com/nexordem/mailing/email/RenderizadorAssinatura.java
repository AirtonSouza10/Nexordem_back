package com.nexordem.mailing.email;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.web.util.HtmlUtils;

import com.nexordem.email.MarcaEmail;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.mailing.dto.AssinaturaConteudoDTO;
import com.nexordem.mailing.enumerator.LayoutAssinatura;

/**
 * Monta o HTML da assinatura a partir dos campos do mini-editor: tabela simples com estilos inline (Gmail,
 * Outlook e Apple Mail). Todo texto e escapado e os links aceitam so http(s), mailto e tel.
 */
public final class RenderizadorAssinatura {

    public static final int FOTO_PADRAO = 88;
    public static final int BANNER_PADRAO = 480;
    public static final String COR_PADRAO = "#0E7C70";

    static final String FONTE = "Inter,-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif";
    static final String NAVY = "#0b1b3f";
    static final String SECUNDARIO = "#5b6475";

    private static final Pattern URL = Pattern.compile("^https?://[^\\s\"'<>]+\\.[^\\s\"'<>]+$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern URL_LOCAL = Pattern.compile("^https?://localhost(:\\d+)?/[^\\s\"'<>]*$",
            Pattern.CASE_INSENSITIVE);

    static final Map<String, String> REDES = new LinkedHashMap<>();
    static {
        REDES.put("instagram", "Instagram");
        REDES.put("facebook", "Facebook");
        REDES.put("linkedin", "LinkedIn");
        REDES.put("youtube", "YouTube");
        REDES.put("x", "X");
        REDES.put("whatsapp", "WhatsApp");
        REDES.put("tiktok", "TikTok");
    }

    private RenderizadorAssinatura() {
    }

    /** Recusa enderecos que nao sejam http(s) (javascript:, data: etc.). */
    public static void validar(AssinaturaConteudoDTO c) {
        url(c.fotoUrl(), "foto");
        url(c.bannerUrl(), "banner");
        url(c.bannerLink(), "link do banner");
        url(site(c.site()), "site");
        if (c.redes() != null) {
            for (AssinaturaConteudoDTO.RedeSocial r : c.redes()) {
                url(r.url(), REDES.getOrDefault(r.rede(), r.rede()));
            }
        }
    }

    /**
     * @param logo logotipo da unidade (usado quando {@code usarLogoUnidade}); pode ser nulo
     */
    public static String html(AssinaturaConteudoDTO c, MarcaEmail.Marca logo) {
        validar(c);
        String cor = c.corDestaque() == null || c.corDestaque().isBlank() ? COR_PADRAO : c.corDestaque();
        String imagem = imagem(c, logo);
        boolean vertical = c.layout() == LayoutAssinatura.VERTICAL;

        StringBuilder dados = new StringBuilder();
        dados.append(div("font-size:16px;line-height:1.35;font-weight:700;color:" + NAVY + ";", esc(c.nome())));
        if (preenchido(c.cargo())) {
            dados.append(div("font-size:13px;line-height:1.5;font-weight:600;color:" + cor + ";", esc(c.cargo())));
        }
        if (preenchido(c.organizacao())) {
            dados.append(div("font-size:13px;line-height:1.5;color:" + SECUNDARIO + ";", esc(c.organizacao())));
        }
        StringBuilder contato = new StringBuilder();
        if (preenchido(c.telefone())) {
            contato.append(linhaContato("Tel.", link("tel:" + c.telefone().replaceAll("[^\\d+]", ""),
                    esc(c.telefone().trim()), cor)));
        }
        if (preenchido(c.email())) {
            String e = c.email().trim();
            contato.append(linhaContato("E-mail", link("mailto:" + e, esc(e), cor)));
        }
        if (preenchido(c.site())) {
            String s = site(c.site());
            contato.append(linhaContato("Site", link(s, esc(s.replaceFirst("(?i)^https?://", "").replaceAll("/$", "")),
                    cor)));
        }
        if (!contato.isEmpty()) {
            dados.append("<div style=\"padding-top:8px;\">").append(contato).append("</div>");
        }
        String redes = redes(c.redes(), cor);
        if (!redes.isEmpty()) {
            dados.append("<div style=\"padding-top:8px;font-size:12px;line-height:1.5;color:" + SECUNDARIO + ";\">")
                    .append(redes).append("</div>");
        }

        String td = "font-family:" + FONTE + ";";
        StringBuilder h = new StringBuilder();
        h.append("<table role=\"presentation\" class=\"nx-assinatura\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" ")
                .append("style=\"width:auto;border-collapse:collapse;mso-table-lspace:0pt;mso-table-rspace:0pt;\">");
        if (imagem == null) {
            h.append("<tr><td style=\"").append(td).append("border-left:3px solid ").append(cor)
                    .append(";padding:2px 0 2px 14px;\" valign=\"top\">").append(dados).append("</td></tr>");
        } else if (vertical) {
            h.append("<tr><td style=\"").append(td).append("padding:0 0 12px;\" valign=\"top\">").append(imagem)
                    .append("</td></tr>");
            h.append("<tr><td style=\"").append(td).append("border-top:3px solid ").append(cor)
                    .append(";padding:10px 0 0;\" valign=\"top\">").append(dados).append("</td></tr>");
        } else {
            h.append("<tr><td width=\"").append(larguraImagem(c, logo) + 16).append("\" style=\"").append(td)
                    .append("width:").append(larguraImagem(c, logo) + 16).append("px;padding:0 16px 0 0;\" valign=\"top\">")
                    .append(imagem).append("</td>");
            h.append("<td style=\"").append(td).append("border-left:3px solid ").append(cor)
                    .append(";padding:2px 0 2px 14px;\" valign=\"top\">").append(dados).append("</td></tr>");
        }
        if (preenchido(c.bannerUrl())) {
            int largura = c.bannerLargura() == null ? BANNER_PADRAO : c.bannerLargura();
            String img = "<img src=\"" + esc(c.bannerUrl().trim()) + "\" width=\"" + largura
                    + "\" alt=\"" + esc(c.nome()) + "\" style=\"display:block;border:0;outline:none;"
                    + "text-decoration:none;width:" + largura + "px;max-width:100%;height:auto;\">";
            if (preenchido(c.bannerLink())) {
                img = "<a href=\"" + esc(c.bannerLink().trim()) + "\" target=\"_blank\" style=\"text-decoration:none;\">"
                        + img + "</a>";
            }
            h.append("<tr><td colspan=\"").append(imagem != null && !vertical ? 2 : 1).append("\" style=\"").append(td)
                    .append("padding:14px 0 0;\">").append(img).append("</td></tr>");
        }
        h.append("</table>");
        return h.toString();
    }

    private static int larguraImagem(AssinaturaConteudoDTO c, MarcaEmail.Marca logo) {
        if (Boolean.TRUE.equals(c.usarLogoUnidade()) && logo != null) {
            return logo.largura();
        }
        return c.fotoLargura() == null ? FOTO_PADRAO : c.fotoLargura();
    }

    private static String imagem(AssinaturaConteudoDTO c, MarcaEmail.Marca logo) {
        if (Boolean.TRUE.equals(c.usarLogoUnidade()) && logo != null) {
            return logo.img();
        }
        if (!preenchido(c.fotoUrl())) {
            return null;
        }
        int largura = c.fotoLargura() == null ? FOTO_PADRAO : c.fotoLargura();
        String raio = Boolean.TRUE.equals(c.fotoRedonda()) ? "border-radius:50%;" : "border-radius:8px;";
        return "<img src=\"" + esc(c.fotoUrl().trim()) + "\" width=\"" + largura + "\" alt=\"" + esc(c.nome())
                + "\" style=\"display:block;border:0;outline:none;text-decoration:none;width:" + largura
                + "px;max-width:100%;height:auto;" + raio + "\">";
    }

    private static String redes(List<AssinaturaConteudoDTO.RedeSocial> lista, String cor) {
        if (lista == null || lista.isEmpty()) {
            return "";
        }
        StringBuilder s = new StringBuilder();
        for (AssinaturaConteudoDTO.RedeSocial r : lista) {
            if (!preenchido(r.url())) {
                continue;
            }
            if (!s.isEmpty()) {
                s.append(" &nbsp;·&nbsp; ");
            }
            s.append(link(r.url().trim(), esc(REDES.getOrDefault(r.rede(), r.rede())), cor));
        }
        return s.toString();
    }

    private static String linhaContato(String rotulo, String valor) {
        return div("font-size:13px;line-height:1.6;color:" + SECUNDARIO + ";",
                "<span style=\"color:" + SECUNDARIO + ";\">" + rotulo + "</span> " + valor);
    }

    private static String link(String href, String texto, String cor) {
        return "<a href=\"" + esc(href) + "\" target=\"_blank\" style=\"color:" + cor
                + ";text-decoration:none;\">" + texto + "</a>";
    }

    private static String div(String estilo, String conteudo) {
        return "<div style=\"font-family:" + FONTE + ";" + estilo + "\">" + conteudo + "</div>";
    }

    /** "oab.org.br" vira "https://oab.org.br". */
    static String site(String s) {
        if (!preenchido(s)) {
            return null;
        }
        String t = s.trim();
        return t.matches("(?i)^[a-z][a-z0-9+.-]*:.*") ? t : "https://" + t;
    }

    private static void url(String valor, String campo) {
        if (!preenchido(valor)) {
            return;
        }
        String v = valor.trim();
        if (!URL.matcher(v).matches() && !URL_LOCAL.matcher(v).matches()) {
            throw new NegocioException("URL_INVALIDA", "Endereço inválido em " + campo + ": use um link https://.");
        }
    }

    private static boolean preenchido(String s) {
        return s != null && !s.isBlank();
    }

    private static String esc(String s) {
        return HtmlUtils.htmlEscape(s == null ? "" : s.trim(), "UTF-8");
    }
}
