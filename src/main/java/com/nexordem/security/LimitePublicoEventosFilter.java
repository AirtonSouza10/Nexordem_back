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
 * Limites por IP nos POST publicos de eventos: inscricao (poucas por janela), "minha inscricao" (protege o
 * codigo + CPF contra tentativa e erro) e simulacao de preco (chamada enquanto a pessoa preenche).
 */
@Component
public class LimitePublicoEventosFilter extends OncePerRequestFilter {

    private static final String EVENTOS = RequestMappingConstants.PUBLICO + "/eventos/";
    private static final String MINHA = RequestMappingConstants.PUBLICO + "/inscricoes-evento/";
    private static final String DESCADASTRO = RequestMappingConstants.PUBLICO + "/descadastro/";

    private final LimiteRequisicoes inscricao;
    private final LimiteRequisicoes consulta;
    private final LimiteRequisicoes simulacao;
    private final ObjectMapper objectMapper;

    public LimitePublicoEventosFilter(@Value("${api.inscricao.limite:5}") int maximo,
            @Value("${api.inscricao.janela-minutos:10}") long janelaMinutos,
            @Value("${api.eventos.consulta.limite:30}") int maximoConsulta,
            @Value("${api.eventos.simulacao.limite:120}") int maximoSimulacao, ObjectMapper objectMapper) {
        long janela = janelaMinutos * 60_000;
        this.inscricao = new LimiteRequisicoes(maximo, janela, System::currentTimeMillis);
        this.consulta = new LimiteRequisicoes(maximoConsulta, janela, System::currentTimeMillis);
        this.simulacao = new LimiteRequisicoes(maximoSimulacao, janela, System::currentTimeMillis);
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return limite(request) == null;
    }

    private LimiteRequisicoes limite(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())) {
            return null;
        }
        String uri = request.getRequestURI();
        if (uri.startsWith(MINHA) || uri.startsWith(DESCADASTRO)) {
            return consulta;
        }
        if (uri.startsWith(EVENTOS) && uri.endsWith("/inscricoes")) {
            return inscricao;
        }
        if (uri.startsWith(EVENTOS) && uri.endsWith("/simular-preco")) {
            return simulacao;
        }
        return null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (limite(request).permitir(request.getRemoteAddr())) {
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
