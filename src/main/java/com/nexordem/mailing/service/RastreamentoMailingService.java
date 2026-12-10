package com.nexordem.mailing.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import com.nexordem.mailing.entidade.CampanhaEnvio;
import com.nexordem.mailing.entidade.CampanhaMailing;

/**
 * Rastreamento das campanhas (so quando ligado na campanha): pixel de abertura e links de clique que passam
 * pelo backend. O redirecionamento so leva a URLs registradas no envio da propria campanha (sem open redirect).
 */
@Service
public class RastreamentoMailingService {

    /** GIF transparente de 1x1. */
    public static final byte[] PIXEL = Base64.getDecoder()
            .decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7");

    private static final Pattern LINK = Pattern.compile("(<a\\b[^>]*?\\bhref\\s*=\\s*)([\"'])(.*?)\\2",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern FIM_BODY = Pattern.compile("(?i)</body\\s*>");
    private static final int MAX_URL = 2000;

    private final NamedParameterJdbcTemplate jdbc;

    @Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    @Value("${api.front.url:http://localhost:4200}")
    private String frontUrl;

    public RastreamentoMailingService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------ montagem do e-mail

    /**
     * Aplica o rastreamento ligado na campanha ao HTML ja preenchido de um destinatario. {@code cache} guarda os
     * ids dos links da campanha entre os destinatarios do mesmo lote.
     */
    public String aplicar(CampanhaMailing c, CampanhaEnvio e, String html, Map<String, Long> cache) {
        String r = html;
        if (c.isRastrearCliques()) {
            r = reescreverLinks(c.getId(), e.getTokenRastreio(), r, cache);
        }
        if (c.isRastrearAberturas()) {
            r = inserirPixel(r, e.getTokenRastreio());
        }
        return r;
    }

    String reescreverLinks(Long campanhaId, String token, String html, Map<String, Long> cache) {
        Matcher m = LINK.matcher(html);
        StringBuilder sb = new StringBuilder(html.length() + 512);
        while (m.find()) {
            String url = HtmlUtils.htmlUnescape(m.group(3).trim());
            if (!rastreavel(url)) {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
                continue;
            }
            Long id = cache.computeIfAbsent(url, u -> registrarLink(campanhaId, u));
            String novo = apiUrl + "/api/v1/publico/mailing/r/" + token + "/" + id;
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1) + m.group(2) + novo + m.group(2)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Links http(s) do conteudo; os do proprio mailing (descadastro, preferencias, versao web) ficam diretos. */
    boolean rastreavel(String url) {
        String u = url.toLowerCase();
        if (!(u.startsWith("http://") || u.startsWith("https://")) || url.length() > MAX_URL
                || url.startsWith(frontUrl + "/m/") || url.startsWith(apiUrl + "/api/v1/publico/mailing/")) {
            return false;
        }
        // so links com endereco de verdade (o "https://" vazio dos templates fica como esta)
        try {
            String host = java.net.URI.create(url.replace(" ", "%20")).getHost();
            return host != null && !host.isBlank();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    String inserirPixel(String html, String token) {
        String img = "<img src=\"" + apiUrl + "/api/v1/publico/mailing/t/o/" + token + ".gif\" width=\"1\" height=\"1\""
                + " alt=\"\" style=\"display:block;width:1px;height:1px;border:0;\" />";
        Matcher m = FIM_BODY.matcher(html);
        int fim = -1;
        while (m.find()) {
            fim = m.start();
        }
        return fim < 0 ? html + img : html.substring(0, fim) + img + html.substring(fim);
    }

    private Long registrarLink(Long campanhaId, String url) {
        MapSqlParameterSource p = new MapSqlParameterSource().addValue("c", campanhaId).addValue("u", url)
                .addValue("h", hash(url));
        jdbc.update("""
                insert into mailing_campanha_link (campanha_id, url, url_hash) values (:c, :u, :h)
                on conflict (campanha_id, url_hash) do nothing""", p);
        return jdbc.queryForObject("select id from mailing_campanha_link where campanha_id = :c and url_hash = :h", p,
                Long.class);
    }

    static String hash(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ------------------------------------------------------------------ registro

    /** Abertura pelo pixel. Token desconhecido nao faz nada (o pixel e devolvido do mesmo jeito). */
    @Transactional
    public void abertura(String token) {
        if (!tokenValido(token)) {
            return;
        }
        MapSqlParameterSource p = new MapSqlParameterSource("t", token);
        primeiraAbertura(p);
        jdbc.update("update mailing_campanha_envio set total_aberturas = total_aberturas + 1 where token_rastreio = :t",
                p);
    }

    /** Clique: devolve a URL de destino, ou null se o token ou o link nao forem desta campanha. */
    @Transactional
    public String clique(String token, Long linkId, String userAgent) {
        if (!tokenValido(token) || linkId == null) {
            return null;
        }
        MapSqlParameterSource p = new MapSqlParameterSource("t", token).addValue("l", linkId);
        List<Map<String, Object>> achado = jdbc.queryForList("""
                select e.id as envio, l.url as url from mailing_campanha_envio e
                join mailing_campanha_link l on l.campanha_id = e.campanha_id
                where e.token_rastreio = :t and l.id = :l""", p);
        if (achado.isEmpty()) {
            return null;
        }
        Long envioId = ((Number) achado.get(0).get("envio")).longValue();
        String url = (String) achado.get(0).get("url");
        p.addValue("e", envioId).addValue("u", url).addValue("ua", resumir(userAgent));
        jdbc.update("""
                insert into mailing_clique_link (campanha_envio_id, link_id, url_original, user_agent)
                values (:e, :l, :u, :ua)""", p);
        jdbc.update("update mailing_campanha_link set total_cliques = total_cliques + 1 where id = :l", p);
        List<Long> campanha = jdbc.queryForList("""
                update mailing_campanha_envio set clicado_em = now() where id = :e and clicado_em is null
                returning campanha_id""", p, Long.class);
        if (!campanha.isEmpty()) {
            jdbc.update("update mailing_campanha set total_cliques = total_cliques + 1 where id = :c",
                    new MapSqlParameterSource("c", campanha.get(0)));
        }
        jdbc.update("update mailing_campanha_envio set total_cliques = total_cliques + 1 where id = :e", p);
        // quem clicou abriu o e-mail, mesmo que o cliente tenha bloqueado as imagens
        if (primeiraAbertura(p)) {
            jdbc.update("update mailing_campanha_envio set total_aberturas = total_aberturas + 1 where id = :e", p);
        }
        return url;
    }

    private boolean primeiraAbertura(MapSqlParameterSource p) {
        List<Long> campanha = jdbc.queryForList("""
                update mailing_campanha_envio set aberto_em = now() where token_rastreio = :t and aberto_em is null
                returning campanha_id""", p, Long.class);
        if (campanha.isEmpty()) {
            return false;
        }
        jdbc.update("update mailing_campanha set total_aberturas = total_aberturas + 1 where id = :c",
                new MapSqlParameterSource("c", campanha.get(0)));
        return true;
    }

    private static boolean tokenValido(String token) {
        return token != null && token.length() >= 20 && token.length() <= 64;
    }

    /** User-Agent em uma linha, limitado ao tamanho da coluna. */
    static String resumir(String ua) {
        if (ua == null || ua.isBlank()) {
            return null;
        }
        String s = ua.replaceAll("\\s+", " ").trim();
        return s.length() > 120 ? s.substring(0, 120) : s;
    }
}
