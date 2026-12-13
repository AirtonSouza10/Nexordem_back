package com.nexordem.hub;

import java.io.IOException;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Apaga a empresa marcada por um fluxo publico ao fim da requisicao (a thread volta para o pool limpa). */
@Component
public class LimpezaEmpresaDaAcaoFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } finally {
            EmpresaDaAcaoPublica.limpar();
        }
    }
}
