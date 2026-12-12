package com.nexordem.certificado.design;

import java.util.HashMap;
import java.util.Map;

import com.nexordem.exceptions.NegocioException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Modo "so conteudo": quem usa o modelo troca apenas os textos marcados como editaveis; layout, cores, fontes,
 * imagens e posicoes ficam como o dono do modelo deixou.
 */
public final class ConteudoDesign {

    private ConteudoDesign() {
    }

    /** Recusa qualquer diferenca entre os dois designs alem do texto dos elementos editaveis. */
    public static void exigirSoTextosEditaveis(JsonNode original, JsonNode novo) {
        Map<String, String> textosNovos = new HashMap<>();
        for (JsonNode p : novo.path("paginas")) {
            for (JsonNode e : p.path("elementos")) {
                textosNovos.put(p.path("id").asString("") + "/" + e.path("id").asString(""),
                        e.path("props").path("texto").asString(null));
            }
        }
        // o original com os textos editaveis trocados pelos novos tem de ficar igual ao novo
        ObjectNode esperado = (ObjectNode) original.deepCopy();
        for (JsonNode p : esperado.path("paginas")) {
            for (JsonNode e : p.path("elementos")) {
                if (e.path("editavel").asBoolean(false) && "texto".equals(e.path("tipo").asString())) {
                    String t = textosNovos.get(p.path("id").asString("") + "/" + e.path("id").asString(""));
                    if (t != null) {
                        ((ObjectNode) e.path("props")).put("texto", t);
                    }
                }
            }
        }
        if (!esperado.equals(novo)) {
            throw new NegocioException("MODELO_SO_CONTEUDO",
                    "Este modelo só permite trocar os textos marcados como editáveis.");
        }
    }
}
