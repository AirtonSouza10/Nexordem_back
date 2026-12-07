package com.nexordem.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import com.nexordem.exceptions.NegocioException;

import lombok.extern.slf4j.Slf4j;

/**
 * Captcha do Cloudflare Turnstile nos formularios publicos. So vale quando TURNSTILE_SECRET esta definido;
 * sem a chave, a protecao fica no limite por IP e no campo armadilha (honeypot).
 */
@Slf4j
@Service
public class CaptchaService {

    private static final String URL = "https://challenges.cloudflare.com/turnstile/v0/siteverify";

    private final String segredo;
    private final String chaveSite;
    private final RestClient http = RestClient.create();

    public CaptchaService(@Value("${api.turnstile.secret:}") String segredo,
            @Value("${api.turnstile.site-key:}") String chaveSite) {
        this.segredo = segredo;
        this.chaveSite = chaveSite;
    }

    public boolean ativo() {
        return !segredo.isBlank() && !chaveSite.isBlank();
    }

    /** Chave publica para o widget do front (nula quando o captcha esta desligado). */
    public String chaveSite() {
        return ativo() ? chaveSite : null;
    }

    public void verificar(String token, String ip) {
        if (!ativo()) {
            return;
        }
        if (token == null || token.isBlank()) {
            throw new NegocioException("CAPTCHA_OBRIGATORIO", "Confirme que você não é um robô.");
        }
        var corpo = new LinkedMultiValueMap<String, String>();
        corpo.add("secret", segredo);
        corpo.add("response", token);
        if (ip != null) {
            corpo.add("remoteip", ip);
        }
        Resposta r;
        try {
            r = http.post().uri(URL).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(corpo).retrieve()
                    .body(Resposta.class);
        } catch (RuntimeException e) {
            log.warn("Falha ao validar o captcha: {}", e.getMessage());
            throw new NegocioException("CAPTCHA_INDISPONIVEL",
                    "Não foi possível validar o captcha agora. Tente de novo em instantes.");
        }
        if (r == null || !r.success()) {
            throw new NegocioException("CAPTCHA_INVALIDO", "Captcha inválido ou expirado. Tente de novo.");
        }
    }

    record Resposta(boolean success) {
    }
}
