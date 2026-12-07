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

/** Limita o envio do formulario publico de inscricao por IP (protecao contra abuso e robos). */
@Component
public class LimiteInscricaoFilter extends OncePerRequestFilter {

    private static final String ROTA = RequestMappingConstants.PUBLICO + "/inscricoes";

    private final LimiteRequisicoes limite;
    private final ObjectMapper objectMapper;

    public LimiteInscricaoFilter(@Value("${api.inscricao.limite:5}") int maximo,
            @Value("${api.inscricao.janela-minutos:10}") long janelaMinutos, ObjectMapper objectMapper) {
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
                "Muitas inscrições enviadas em pouco tempo. Aguarde alguns minutos e tente novamente.")));
    }
}
