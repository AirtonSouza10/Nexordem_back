package com.nexordem.mailing.email;

import com.nexordem.variaveis.MotorVariaveis;
import java.util.Map;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * E-mails automaticos de eventos feitos no editor visual do mailing: o documento ja vem completo, entao nao
 * leva o layout padrao dos modelos simples. O rodape obrigatorio do mailing (descadastro de campanhas) vira um
 * aviso de e-mail transacional, porque esses e-mails decorrem da inscricao e nao de uma lista.
 */
public final class ModeloVisualEvento {

    static final String AVISO = "<strong>{{unidade.nome}}</strong><br>"
            + "Você recebeu este e-mail por causa da sua inscrição em um evento da {{unidade.nome}}.";

    private ModeloVisualEvento() {
    }

    public static String renderizar(String html, Map<String, String> valores, Map<String, String> brutos) {
        String limpo = adaptarRodape(SanitizadorHtmlEmail.limpar(html));
        return MotorVariaveis.html(com.nexordem.variaveis.Condicoes.aplicar(limpo, valores, brutos), valores, brutos);
    }

    /** Troca o texto do rodape do mailing (links de descadastro e preferencias) pelo aviso transacional. */
    public static String adaptarRodape(String html) {
        if (html == null || !html.contains("nx-rodape")) {
            return html;
        }
        Document d = Jsoup.parse(html);
        d.outputSettings().prettyPrint(false);
        boolean mudou = false;
        for (Element link : d.select(".nx-rodape a[href*=link.descadastro]")) {
            Element texto = link.parent();
            if (texto != null) {
                texto.html(AVISO);
                mudou = true;
            }
        }
        return mudou ? d.outerHtml() : html;
    }
}
