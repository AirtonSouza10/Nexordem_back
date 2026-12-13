package com.nexordem.hub.publico;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.exceptions.ErroResponse;
import com.nexordem.security.LimiteRequisicoes;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/** Limita por IP o formulario "Fale conosco" da pagina publica (protecao contra abuso e robos). */
@Component
public class LimiteContatoComercialFilter extends OncePerRequestFilter {

    private static final String ROTA = RequestMappingConstants.PUBLICO + "/contato";

    private final LimiteRequisicoes limite;
    private final ObjectMapper objectMapper;

    public LimiteContatoComercialFilter(@Value("${api.hub.contato.limite:5}") int maximo,
            @Value("${api.hub.contato.janela-minutos:60}") long janelaMinutos, ObjectMapper objectMapper) {
        this.limite = new LimiteRequisicoes(maximo, janelaMinutos * 60_000, System::currentTimeMillis);
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && ROTA.equals(request.getRequestURI()));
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
                "Muitas mensagens em pouco tempo. Aguarde e tente novamente.")));
    }
}
