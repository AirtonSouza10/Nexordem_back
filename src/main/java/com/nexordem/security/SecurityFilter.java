package com.nexordem.security;

import java.io.IOException;
import java.util.Objects;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.PapelPlataforma;
import com.nexordem.enumerator.Perfil;
import com.nexordem.hub.AcessoSistemaService;
import com.nexordem.hub.CatalogoSistemas;
import com.nexordem.repository.UsuarioRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/** Le o Bearer token, valida e popula o SecurityContext (mesmo fluxo do JWTSpring3). */
@Component
@RequiredArgsConstructor
public class SecurityFilter extends OncePerRequestFilter {

    private final TokenService tokenService;
    private final UsuarioRepository usuarioRepository;
    private final AcessoSistemaService acessoSistemas;

    /** Atributo da requisicao com a recusa do controle por sistema ({@link AcessoSistemaService.Acesso}). */
    public static final String ACESSO_NEGADO = "hub.acessoNegado";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String token = recoverToken(request);

        if (Objects.nonNull(token)) {
            String login = tokenService.validateToken(token, TokenService.TIPO_ACCESS);

            if (!login.isEmpty()) {
                usuarioRepository.findByEmailIgnoreCase(login)
                        .filter(u -> u.isAtivo())
                        .ifPresent(user -> {
                            definirPerfil(request, user);
                            // permissoes sempre do banco (a claim "roles" do token nao e mais usada)
                            var authentication = new UsernamePasswordAuthenticationToken(user, null,
                                    user.getAuthorities());
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                        });
            }
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Perfil do usuario no sistema dono da rota. Rota comum do hub: o perfil gravado. Sistema recusado (empresa
     * suspensa, sistema nao liberado ou sem acesso): marca a requisicao, e {@link AcessoPorPerfil} devolve 403.
     */
    private void definirPerfil(HttpServletRequest request, Usuario user) {
        if (user.getPapel() == PapelPlataforma.ADMIN_MASTER) {
            user.setPerfilNaRequisicao(Perfil.ADMIN_MASTER);
            return;
        }
        String uri = request.getRequestURI().substring(request.getContextPath().length());
        CatalogoSistemas.sistemaDaRota(uri).ifPresent(sistema -> {
            AcessoSistemaService.Acesso acesso = acessoSistemas.avaliar(user, sistema);
            if (acesso.isLiberado()) {
                user.setPerfilNaRequisicao(acesso.perfil());
            } else {
                request.setAttribute(ACESSO_NEGADO, acesso);
            }
        });
    }

    private String recoverToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        return authHeader.substring(7);
    }
}
