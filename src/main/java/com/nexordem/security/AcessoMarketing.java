package com.nexordem.security;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import com.nexordem.enumerator.Perfil;

/**
 * Exige login e, para o perfil MARKETING, libera so o Mailing e o necessario para o shell (proprio usuario,
 * unidades e logotipos para leitura). Os demais perfis seguem as regras de cada endpoint.
 */
public final class AcessoMarketing implements AuthorizationManager<RequestAuthorizationContext> {

    private static final String ROLE = Perfil.MARKETING.getRole();
    private static final List<String> LIVRES = List.of("/api/v1/mailing/", "/api/v1/usuarios/me/", "/api/v1/auth/");
    private static final List<String> LEITURA = List.of("/api/v1/unidades", "/api/v1/logotipos");

    @Override
    public AuthorizationResult authorize(Supplier<? extends Authentication> autenticacao,
            RequestAuthorizationContext contexto) {
        Authentication a = autenticacao.get();
        if (a == null || !a.isAuthenticated() || a.getPrincipal() == null || "anonymousUser".equals(a.getPrincipal())) {
            return new AuthorizationDecision(false);
        }
        boolean marketing = a.getAuthorities().stream().anyMatch(g -> ROLE.equals(g.getAuthority()));
        if (!marketing) {
            return new AuthorizationDecision(true);
        }
        var req = contexto.getRequest();
        String uri = req.getRequestURI().substring(req.getContextPath().length());
        if (LIVRES.stream().anyMatch(uri::startsWith) || uri.equals("/api/v1/mailing")) {
            return new AuthorizationDecision(true);
        }
        boolean leitura = "GET".equals(req.getMethod())
                && LEITURA.stream().anyMatch(p -> uri.equals(p) || uri.startsWith(p + "/"));
        return new AuthorizationDecision(leitura);
    }
}
