package com.nexordem.variaveis;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Secoes Mustache dos modelos antigos: {{#comissao.nome}}...{{/comissao.nome}} e {{^x}}...{{/x}}. */
final class Secoes {

    private static final Pattern SECAO = Pattern.compile("\\{\\{\\s*[#^/]\\s*([A-Za-z][\\w.]*)\\s*\\}\\}");

    private Secoes() {
    }

    static Set<String> nomes(String texto) {
        Set<String> r = new LinkedHashSet<>();
        Matcher m = SECAO.matcher(texto);
        while (m.find()) {
            r.add(m.group(1));
        }
        return r;
    }
}
