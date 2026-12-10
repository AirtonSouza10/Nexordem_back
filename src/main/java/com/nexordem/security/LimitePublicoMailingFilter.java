package com.nexordem.security;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.exceptions.ErroResponse;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/**
 * Limite por IP nos links publicos do mailing (descadastro, preferencias, ver no navegador, confirmacao de
 * remetente): protege os tokens contra tentativa e erro. Imagens dos templates e o webhook de retornos ficam de
 * fora (o webhook tem segredo proprio e pode mandar muitos de uma vez).
 */
@Component
public class LimitePublicoMailingFilter extends OncePerRequestFilter {

    private static final String BASE = RequestMappingConstants.PUBLICO + "/mailing/";

    private final LimiteRequisicoes limite;
    private final ObjectMapper objectMapper;

    public LimitePublicoMailingFilter(@Value("${api.mailing.publico.limite:60}") int maximo,
            @Value("${api.mailing.publico.janela-minutos:10}") long janelaMinutos, ObjectMapper objectMapper) {
        this.limite = new LimiteRequisicoes(maximo, janelaMinutos * 60_000, System::currentTimeMillis);
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        // pixel de abertura e cliques: muitos acessos legitimos atras do mesmo IP (empresas); o token ja limita o efeito
        return !uri.startsWith(BASE) || uri.startsWith(BASE + "templates/") || uri.startsWith(BASE + "retornos")
                || uri.startsWith(BASE + "t/") || uri.startsWith(BASE + "r/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (limite.permitir(request.getRemoteAddr())) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(ErroResponse.of("MUITAS_REQUISICOES",
                "Muitas tentativas em pouco tempo. Aguarde alguns minutos e tente novamente.")));
    }
}
