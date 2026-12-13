package com.nexordem.security;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTCreationException;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.nexordem.entidade.Usuario;

/**
 * Geracao e validacao de JWT (auth0 java-jwt, HMAC256), no mesmo padrao do JWTSpring3,
 * acrescido do refresh token (claim "tipo" = access | refresh).
 */
@Service
public class TokenService {

    public static final String ISSUER = "nexordem-api";
    public static final String TIPO_ACCESS = "access";
    public static final String TIPO_REFRESH = "refresh";

    private final Algorithm algorithm;
    private final long accessMinutos;
    private final long refreshHoras;

    public TokenService(@Value("${api.security.token.secret}") String secret,
            @Value("${api.security.token.access-minutos:15}") long accessMinutos,
            @Value("${api.security.token.refresh-horas:168}") long refreshHoras) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET precisa ter pelo menos 32 caracteres.");
        }
        this.algorithm = Algorithm.HMAC256(secret);
        this.accessMinutos = accessMinutos;
        this.refreshHoras = refreshHoras;
    }

    public String generateAccessToken(Usuario usuario) {
        String roles = usuario.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .collect(Collectors.joining(","));
        // "roles" fica so por compatibilidade: as permissoes vem do banco a cada requisicao
        return gerar(usuario, TIPO_ACCESS, getAccessExpiration()).withClaim("roles", roles)
                .withClaim("eid", usuario.getEmpresa() == null ? null : usuario.getEmpresa().getId())
                .withClaim("pap", usuario.getPapel() == null ? null : usuario.getPapel().name()).sign(algorithm);
    }

    public String generateRefreshToken(Usuario usuario) {
        return gerar(usuario, TIPO_REFRESH, Instant.now().plus(refreshHoras, ChronoUnit.HOURS)).sign(algorithm);
    }

    public Instant getAccessExpiration() {
        return Instant.now().plus(accessMinutos, ChronoUnit.MINUTES);
    }

    private com.auth0.jwt.JWTCreator.Builder gerar(Usuario usuario, String tipo, Instant expiracao) {
        try {
            return JWT.create()
                    .withIssuer(ISSUER)
                    .withSubject(usuario.getEmail())
                    .withClaim("uid", usuario.getId())
                    .withClaim("tipo", tipo)
                    .withIssuedAt(Instant.now())
                    .withExpiresAt(expiracao);
        } catch (JWTCreationException e) {
            throw new IllegalStateException("Erro ao gerar token", e);
        }
    }

    /** Retorna o login (e-mail) se o token for valido e do tipo esperado; caso contrario, string vazia. */
    public String validateToken(String token, String tipoEsperado) {
        DecodedJWT jwt = decode(token);
        if (jwt == null || !tipoEsperado.equals(jwt.getClaim("tipo").asString())) {
            return "";
        }
        return jwt.getSubject();
    }

    public List<String> getRolesFromToken(String token) {
        DecodedJWT jwt = decode(token);
        if (jwt == null || jwt.getClaim("roles").isMissing()) {
            return List.of();
        }
        return Arrays.stream(jwt.getClaim("roles").asString().split(",")).filter(r -> !r.isBlank()).toList();
    }

    private DecodedJWT decode(String token) {
        try {
            return JWT.require(algorithm).withIssuer(ISSUER).build().verify(token);
        } catch (JWTVerificationException e) {
            return null;
        }
    }
}
