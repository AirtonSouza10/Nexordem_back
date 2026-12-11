package com.nexordem.mailing.email;

import com.nexordem.variaveis.MotorVariaveis;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import com.nexordem.mailing.dto.ChecagemEmailDTO;
import com.nexordem.mailing.dto.ChecagemEmailDTO.Nivel;
import com.nexordem.mailing.dto.VerificacaoEmailDTO;
import com.nexordem.mailing.service.EmailsMailing;

/**
 * Checagens antes de enviar: assunto, link de descadastro (bloqueia), imagens sem texto alternativo, links
 * vazios ou mal escritos, variaveis desconhecidas e tamanho do HTML (o Gmail corta acima de ~102 KB).
 * Os links sao conferidos pela forma (nao sao acessados).
 */
public final class ChecagensEmail {

    /** Limite em que o Gmail passa a cortar a mensagem ("[Mensagem cortada]"). */
    public static final int LIMITE_GMAIL = 102 * 1024;
    private static final Pattern DESCADASTRO = Pattern.compile("\\{\\{\\s*link\\.descadastro\\s*\\}\\}");
    private static final Pattern SO_VARIAVEL = Pattern.compile("^\\{\\{[^}]+\\}\\}$");
    /** Imagens menores que isso (icones de redes sociais, espacadores) nao precisam de alt. */
    private static final int ICONE = 40;

    private ChecagensEmail() {
    }

    /**
     * @param html HTML compilado e ja limpo, antes de preencher as variaveis
     * @param conhecidas variaveis validas (as padrao e os campos extras da unidade)
     */
    public static VerificacaoEmailDTO verificar(String assunto, String html, Set<String> conhecidas) {
        List<ChecagemEmailDTO> itens = new ArrayList<>();
        String h = MotorVariaveis.decodificar(html == null ? "" : html);
        Document d = Jsoup.parse(h);

        if (assunto == null || assunto.isBlank()) {
            itens.add(new ChecagemEmailDTO(Nivel.ERRO, "ASSUNTO_VAZIO", "Preencha o assunto.", List.of()));
        } else if (assunto.length() > 150) {
            itens.add(new ChecagemEmailDTO(Nivel.ALERTA, "ASSUNTO_LONGO",
                    "O assunto tem " + assunto.length() + " caracteres; acima de 60 ele costuma ser cortado.",
                    List.of()));
        }

        boolean temDescadastro = d.select("a[href]").stream()
                .anyMatch(a -> DESCADASTRO.matcher(a.attr("href")).find());
        if (!temDescadastro) {
            itens.add(new ChecagemEmailDTO(Nivel.ERRO, "SEM_DESCADASTRO",
                    "Falta o link de descadastro. Use o bloco \"Rodapé\" ou um link com {{link.descadastro}}.",
                    List.of()));
        }

        List<String> semAlt = new ArrayList<>();
        for (Element img : d.select("img")) {
            if (!img.attr("alt").isBlank() || pequena(img)) {
                continue;
            }
            semAlt.add(nomeImagem(img.attr("src")));
        }
        if (!semAlt.isEmpty()) {
            itens.add(new ChecagemEmailDTO(Nivel.ALERTA, "IMAGEM_SEM_ALT",
                    semAlt.size() == 1 ? "1 imagem está sem texto alternativo."
                            : semAlt.size() + " imagens estão sem texto alternativo.",
                    limitar(semAlt)));
        }

        Set<String> vazios = new LinkedHashSet<>();
        Set<String> invalidos = new LinkedHashSet<>();
        for (Element a : d.select("a")) {
            String href = a.attr("href").trim();
            String rotulo = rotulo(a);
            if (href.isEmpty() || href.equals("#") || href.matches("(?i)https?://")) {
                vazios.add(rotulo);
            } else if (!linkValido(href)) {
                invalidos.add(href.length() > 80 ? href.substring(0, 80) + "…" : href);
            }
        }
        if (!vazios.isEmpty()) {
            itens.add(new ChecagemEmailDTO(Nivel.ALERTA, "LINK_VAZIO",
                    vazios.size() == 1 ? "1 link está sem endereço." : vazios.size() + " links estão sem endereço.",
                    limitar(new ArrayList<>(vazios))));
        }
        if (!invalidos.isEmpty()) {
            itens.add(new ChecagemEmailDTO(Nivel.ALERTA, "LINK_INVALIDO",
                    invalidos.size() == 1 ? "1 link parece mal escrito." : invalidos.size() + " links parecem mal escritos.",
                    limitar(new ArrayList<>(invalidos))));
        }

        java.util.Set<String> usadas = new LinkedHashSet<>(MotorVariaveis.usadas(assunto == null ? "" : assunto));
        usadas.addAll(MotorVariaveis.usadas(h));
        List<String> desconhecidas = usadas.stream().filter(v -> !conhecidas.contains(v)).toList();
        if (!desconhecidas.isEmpty()) {
            itens.add(new ChecagemEmailDTO(Nivel.ERRO, "VARIAVEL_DESCONHECIDA",
                    "Há variáveis que não existem. Corrija ou remova antes de enviar.",
                    limitar(desconhecidas.stream().map(v -> "{{" + v + "}}").toList())));
        }

        int tamanho = h.getBytes(StandardCharsets.UTF_8).length;
        if (tamanho > LIMITE_GMAIL) {
            itens.add(new ChecagemEmailDTO(Nivel.ALERTA, "HTML_GRANDE",
                    "O e-mail tem " + (tamanho / 1024) + " KB; o Gmail corta mensagens acima de 102 KB.",
                    List.of()));
        }

        boolean bloqueia = itens.stream().anyMatch(i -> i.nivel() == Nivel.ERRO);
        return new VerificacaoEmailDTO(!bloqueia, itens, tamanho, TextoPlano.gerar(h));
    }

    static boolean linkValido(String href) {
        if (SO_VARIAVEL.matcher(href).matches()) {
            return true;
        }
        String lower = href.toLowerCase();
        if (lower.startsWith("mailto:")) {
            String email = href.substring(7).split("\\?")[0];
            return EmailsMailing.valido(EmailsMailing.normalizar(email));
        }
        if (lower.startsWith("tel:")) {
            return href.substring(4).replaceAll("[\\s().-]", "").matches("\\+?\\d{6,15}");
        }
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return false;
        }
        // variaveis dentro do endereco (ex.: ?email={{contato.email}}) nao invalidam o link
        String semVariaveis = href.replaceAll("\\{\\{[^}]*\\}\\}", "x").replace(" ", "%20");
        try {
            URI u = new URI(semVariaveis);
            String host = u.getHost();
            return host != null && (host.contains(".") || host.equals("localhost")) && !host.endsWith(".")
                    && !host.startsWith(".");
        } catch (URISyntaxException e) {
            return false;
        }
    }

    private static boolean pequena(Element img) {
        try {
            String w = img.attr("width").replace("px", "").trim();
            return !w.isEmpty() && Integer.parseInt(w) <= ICONE;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String nomeImagem(String src) {
        if (src == null || src.isBlank()) {
            return "(imagem sem endereço)";
        }
        if (src.startsWith("data:")) {
            return "(imagem embutida)";
        }
        String s = src.replaceAll("[?#].*$", "");
        String n = s.substring(s.lastIndexOf('/') + 1);
        return n.isBlank() ? s : n;
    }

    private static String rotulo(Element a) {
        String t = a.text().trim();
        if (t.isEmpty()) {
            t = a.select("img[alt]").attr("alt").trim();
        }
        if (t.isEmpty()) {
            t = "(link sem texto)";
        }
        return t.length() > 60 ? t.substring(0, 60) + "…" : t;
    }

    private static List<String> limitar(List<String> l) {
        return l.size() > 8 ? l.subList(0, 8) : l;
    }
}
