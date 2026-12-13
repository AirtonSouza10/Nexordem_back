package com.nexordem.certificado.design;

import java.util.Set;
import java.util.regex.Pattern;

import com.nexordem.exceptions.NegocioException;

import tools.jackson.databind.JsonNode;

/**
 * Confere o design antes de desenhar ou salvar: versao, limites de tamanho, tipos conhecidos, cores so em hexadecimal,
 * fontes do catalogo e arquivos so do proprio sistema ("arquivo:&lt;uuid&gt;"). Assim nada do JSON vira CSS ou URL
 * arbitraria dentro do Chromium.
 */
public final class ValidadorDesign {

    public static final int VERSAO = 1;
    public static final int MAX_PAGINAS = 2;
    public static final int MAX_ELEMENTOS = 150;
    public static final int MAX_TEXTO = 2000;

    private static final Pattern COR = Pattern.compile("#(?:[0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})");
    public static final Pattern ARQUIVO = Pattern.compile(
            "arquivo:([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})");
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{1,40}");
    private static final Pattern VARIAVEL = Pattern.compile("[A-Za-z][\\w.]{0,80}");
    private static final Set<String> TIPOS = Set.of("texto", "imagem", "forma", "qrcode", "assinatura",
            "assinaturas", "logotipo", "moldura", "programacao");
    private static final Set<String> OPERADORES = Set.of("preenchido", "vazio", "igual", "diferente", "contem");
    private static final Pattern LOGOTIPO = Pattern.compile(
            "unidade\\.logo|unidade\\.logoFundoEscuro|unidade\\.simbolo|unidade\\.logoMonocromatico|sistema\\.logo"
                    + "|evento\\.parceiros|parceiro:\\d{1,12}");
    private static final Set<String> FUNDOS = Set.of("cor", "degrade", "imagem", "pdf");

    private ValidadorDesign() {
    }

    public static void validar(JsonNode d) {
        validar(d, Set.of());
    }

    /** @param familiasExtras fontes enviadas pela unidade que o design pode usar */
    public static void validar(JsonNode d, Set<String> familiasExtras) {
        if (d == null || !d.isObject()) {
            erro("Design vazio.");
        }
        if (d.path("versao").asInt(0) != VERSAO) {
            erro("Versão do design não suportada.");
        }
        JsonNode pg = d.path("pagina");
        double largura = numero(pg, "largura", 50, 1000);
        double altura = numero(pg, "altura", 50, 1000);
        texto(pg, "orientacao", Set.of("PAISAGEM", "RETRATO"));
        JsonNode paginas = d.path("paginas");
        if (!paginas.isArray() || paginas.isEmpty() || paginas.size() > MAX_PAGINAS) {
            erro("O certificado tem de ter 1 ou " + MAX_PAGINAS + " páginas.");
        }
        for (JsonNode p : paginas) {
            id(p);
            fundo(p.path("fundo"));
            JsonNode els = p.path("elementos");
            if (!els.isArray() || els.size() > MAX_ELEMENTOS) {
                erro("Cada página aceita até " + MAX_ELEMENTOS + " elementos.");
            }
            for (JsonNode e : els) {
                elemento(e, largura, altura, familiasExtras);
            }
        }
    }

    private static void fundo(JsonNode f) {
        if (f.isMissingNode() || f.isNull()) {
            return;
        }
        String tipo = texto(f, "tipo", FUNDOS);
        switch (tipo) {
            case "cor" -> cor(f, "cor", true);
            case "degrade" -> {
                cor(f, "de", true);
                cor(f, "para", true);
                numero(f, "angulo", -360, 360);
            }
            case "imagem" -> {
                arquivo(f, "arquivo", true);
                opcional(f, "opacidade", 0, 1);
                if (f.has("ajuste")) {
                    texto(f, "ajuste", Set.of("cobrir", "conter"));
                }
            }
            default -> {
                arquivo(f, "arquivo", true);
                arquivo(f, "previa", false);
            }
        }
    }

    private static void elemento(JsonNode e, double largura, double altura, Set<String> extras) {
        id(e);
        String tipo = texto(e, "tipo", TIPOS);
        numero(e, "x", -largura, largura * 2);
        numero(e, "y", -altura, altura * 2);
        numero(e, "largura", 0.1, 2000);
        numero(e, "altura", 0, 2000);
        opcional(e, "rotacao", -360, 360);
        opcional(e, "opacidade", 0, 1);
        if (e.has("condicao") && !e.get("condicao").isNull()
                && !VARIAVEL.matcher(e.get("condicao").asString()).matches()) {
            erro("Condição inválida no elemento " + e.path("id").asString() + ".");
        }
        JsonNode regra = e.path("regra");
        if (regra.isObject()) {
            if (!VARIAVEL.matcher(regra.path("variavel").asString("")).matches()) {
                erro("Regra \"exibir só se\" sem variável.");
            }
            texto(regra, "operador", OPERADORES);
            if (regra.path("valor").asString("").length() > 200) {
                erro("Valor da regra longo demais.");
            }
        }
        JsonNode p = e.path("props");
        if (!p.isObject()) {
            erro("Elemento sem propriedades.");
        }
        switch (tipo) {
            case "texto" -> {
                if (!p.path("texto").isString() || p.path("texto").asString().length() > MAX_TEXTO) {
                    erro("Texto vazio ou longo demais (até " + MAX_TEXTO + " caracteres).");
                }
                estiloTexto(p, extras);
                opcional(p, "tamanhoMinimo", 4, 300);
                // recuo da primeira linha do paragrafo, em mm (termo de posse)
                opcional(p, "recuoPrimeiraLinha", 0, 50);
            }
            case "imagem" -> arquivo(p, "arquivo", true);
            case "forma" -> {
                texto(p, "forma", Set.of("retangulo", "elipse", "linha"));
                cor(p, "preenchimento", false);
                cor(p, "borda", false);
                opcional(p, "espessura", 0, 50);
                opcional(p, "raio", 0, 500);
            }
            case "qrcode" -> {
                if (!p.path("conteudo").isString() || p.path("conteudo").asString().length() > 500) {
                    erro("Conteúdo do QR code inválido.");
                }
                cor(p, "cor", false);
            }
            case "assinatura" -> {
                numero(p, "indice", 1, 10);
                estiloTexto(p, extras);
                cor(p, "corLinha", false);
            }
            case "assinaturas" -> {
                estiloTexto(p, extras);
                cor(p, "corLinha", false);
            }
            case "logotipo" -> {
                if (!LOGOTIPO.matcher(p.path("chave").asString("")).matches()) {
                    erro("Logotipo inválido.");
                }
            }
            case "moldura" -> {
                if (!Molduras.existe(p.path("chave").asString(""))) {
                    erro("Moldura não encontrada.");
                }
                cor(p, "cor", true);
            }
            default -> {
                estiloTexto(p, extras);
                cor(p, "corCabecalho", false);
                cor(p, "corTextoCabecalho", false);
                cor(p, "corLinhas", false);
            }
        }
    }

    private static void estiloTexto(JsonNode p, Set<String> extras) {
        String fonte = p.path("fonte").asString();
        if (!FontesCertificado.FAMILIAS.contains(fonte) && !extras.contains(fonte)) {
            erro("Fonte não disponível: " + fonte + ".");
        }
        numero(p, "tamanho", 4, 300);
        opcional(p, "peso", 100, 900);
        opcional(p, "entrelinha", 0.5, 4);
        opcional(p, "espacamento", -0.5, 2);
        opcional(p, "espacoPalavras", -0.5, 2);
        cor(p, "cor", false);
        if (p.has("alinhamento")) {
            texto(p, "alinhamento", Set.of("esquerda", "centro", "direita", "justificado"));
        }
    }

    private static void id(JsonNode n) {
        if (!ID.matcher(n.path("id").asString("")).matches()) {
            erro("Identificador inválido no design.");
        }
    }

    private static double numero(JsonNode n, String campo, double min, double max) {
        JsonNode v = n.path(campo);
        if (!v.isNumber() || !Double.isFinite(v.asDouble()) || v.asDouble() < min || v.asDouble() > max) {
            erro("Valor fora do limite em \"" + campo + "\".");
        }
        return v.asDouble();
    }

    private static void opcional(JsonNode n, String campo, double min, double max) {
        if (n.has(campo) && !n.get(campo).isNull()) {
            numero(n, campo, min, max);
        }
    }

    private static String texto(JsonNode n, String campo, Set<String> permitidos) {
        String v = n.path(campo).asString("");
        if (!permitidos.contains(v)) {
            erro("Valor inválido em \"" + campo + "\".");
        }
        return v;
    }

    private static void cor(JsonNode n, String campo, boolean obrigatoria) {
        JsonNode v = n.path(campo);
        if (v.isMissingNode() || v.isNull()) {
            if (obrigatoria) {
                erro("Cor obrigatória em \"" + campo + "\".");
            }
            return;
        }
        if (!v.isString() || !COR.matcher(v.asString()).matches()) {
            erro("Cor inválida em \"" + campo + "\" (use #RRGGBB).");
        }
    }

    private static void arquivo(JsonNode n, String campo, boolean obrigatorio) {
        JsonNode v = n.path(campo);
        if (v.isMissingNode() || v.isNull()) {
            if (obrigatorio) {
                erro("Arquivo obrigatório em \"" + campo + "\".");
            }
            return;
        }
        if (!v.isString() || !ARQUIVO.matcher(v.asString()).matches()) {
            erro("Só são aceitos arquivos enviados ao sistema.");
        }
    }

    private static void erro(String msg) {
        throw new NegocioException("DESIGN_INVALIDO", msg);
    }
}
