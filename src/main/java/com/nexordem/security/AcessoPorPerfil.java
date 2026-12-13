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
 * Exige login e recorta as rotas por perfil, antes das regras de cada endpoint:
 * <ul>
 * <li>ADMIN_MASTER (dono da plataforma): so as rotas comuns do hub (login e o proprio usuario). Ele nao acessa os
 * dados das empresas pelos sistemas.</li>
 * <li>MARKETING: so o Mailing e o necessario para o shell (proprio usuario, unidades e logotipos para leitura).</li>
 * <li>Demais perfis: seguem as regras de cada endpoint.</li>
 * </ul>
 * Antes disso vale o controle por sistema: o SecurityFilter descobre o sistema dono da rota
 * ({@link com.nexordem.hub.CatalogoSistemas}) e, se a empresa estiver suspensa, o sistema nao estiver liberado ou o
 * usuario nao tiver acesso, a requisicao e recusada com o codigo proprio (EMPRESA_SUSPENSA, SISTEMA_NAO_LIBERADO,
 * SISTEMA_SEM_ACESSO).
 */
public final class AcessoPorPerfil implements AuthorizationManager<RequestAuthorizationContext> {

    private static final String ROLE_MARKETING = Perfil.MARKETING.getRole();
    private static final String ROLE_MASTER = Perfil.ADMIN_MASTER.getRole();

    /** Rotas comuns do hub, livres para qualquer usuario logado. */
    private static final List<String> COMUNS = List.of("/api/v1/usuarios/me/", "/api/v1/auth/", "/api/v1/hub/");
    /** Area do administrador master: so ele entra (os endpoints exigem ADMIN_MASTER). */
    private static final String MASTER = "/api/v1/master/";
    private static final List<String> COMUNS_EXATAS = List.of("/api/v1/usuarios/me");

    private static final List<String> MARKETING_LIVRES = List.of("/api/v1/mailing/");
    private static final List<String> MARKETING_LEITURA = List.of("/api/v1/unidades", "/api/v1/logotipos");

    @Override
    public AuthorizationResult authorize(Supplier<? extends Authentication> autenticacao,
            RequestAuthorizationContext contexto) {
        Authentication a = autenticacao.get();
        if (a == null || !a.isAuthenticated() || a.getPrincipal() == null || "anonymousUser".equals(a.getPrincipal())) {
            return new AuthorizationDecision(false);
        }
        // controle por sistema (SecurityFilter): empresa suspensa, sistema nao liberado ou usuario sem acesso
        if (contexto.getRequest().getAttribute(SecurityFilter.ACESSO_NEGADO) != null) {
            return new AuthorizationDecision(false);
        }
        boolean master = temRole(a, ROLE_MASTER);
        boolean marketing = temRole(a, ROLE_MARKETING);
        if (!master && !marketing) {
            return new AuthorizationDecision(true);
        }
        var req = contexto.getRequest();
        String uri = req.getRequestURI().substring(req.getContextPath().length());
        if (COMUNS.stream().anyMatch(uri::startsWith) || COMUNS_EXATAS.contains(uri)) {
            return new AuthorizationDecision(true);
        }
        if (master) {
            return new AuthorizationDecision(uri.startsWith(MASTER));
        }
        if (MARKETING_LIVRES.stream().anyMatch(uri::startsWith) || uri.equals("/api/v1/mailing")) {
            return new AuthorizationDecision(true);
        }
        boolean leitura = "GET".equals(req.getMethod())
                && MARKETING_LEITURA.stream().anyMatch(p -> uri.equals(p) || uri.startsWith(p + "/"));
        return new AuthorizationDecision(leitura);
    }

    private static boolean temRole(Authentication a, String role) {
        return a.getAuthorities().stream().anyMatch(g -> role.equals(g.getAuthority()));
    }
}
