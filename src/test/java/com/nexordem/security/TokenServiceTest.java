package com.nexordem.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;

class TokenServiceTest {

    private final TokenService tokenService = new TokenService("segredo-de-teste-com-mais-de-32-caracteres", 15, 24);

    private Usuario usuario() {
        Usuario u = new Usuario();
        u.setId(10L);
        u.setEmail("gestor@teste.local");
        u.setPerfil(Perfil.GESTOR);
        return u;
    }

    @Test
    void accessTokenValidoComRoles() {
        String token = tokenService.generateAccessToken(usuario());
        assertThat(tokenService.validateToken(token, TokenService.TIPO_ACCESS)).isEqualTo("gestor@teste.local");
        assertThat(tokenService.getRolesFromToken(token)).containsExactly("ROLE_GESTOR");
    }

    @Test
    void refreshTokenNaoServeComoAccessToken() {
        String refresh = tokenService.generateRefreshToken(usuario());
        assertThat(tokenService.validateToken(refresh, TokenService.TIPO_ACCESS)).isEmpty();
        assertThat(tokenService.validateToken(refresh, TokenService.TIPO_REFRESH)).isEqualTo("gestor@teste.local");
    }

    @Test
    void tokenAdulteradoEInvalido() {
        String token = tokenService.generateAccessToken(usuario()) + "x";
        assertThat(tokenService.validateToken(token, TokenService.TIPO_ACCESS)).isEmpty();
    }

    @Test
    void segredoCurtoNaoEAceito() {
        assertThatThrownBy(() -> new TokenService("curto", 15, 24)).isInstanceOf(IllegalStateException.class);
    }
}
