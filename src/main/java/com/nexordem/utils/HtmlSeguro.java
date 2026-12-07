package com.nexordem.utils;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;

/** Limpa HTML vindo de editores rich text: mantem formatacao e links, remove scripts e eventos. */
public final class HtmlSeguro {

    private static final Safelist PERMITIDO = Safelist.relaxed()
            .addAttributes(":all", "class")
            .addProtocols("a", "href", "http", "https", "mailto")
            .addEnforcedAttribute("a", "rel", "noopener noreferrer");

    private HtmlSeguro() {
    }

    public static String limpar(String html) {
        if (html == null) {
            return null;
        }
        String limpo = Jsoup.clean(html, "", PERMITIDO, new Document.OutputSettings().prettyPrint(false));
        return Jsoup.parse(limpo).text().isBlank() && !limpo.contains("<img") ? null : limpo;
    }
}
