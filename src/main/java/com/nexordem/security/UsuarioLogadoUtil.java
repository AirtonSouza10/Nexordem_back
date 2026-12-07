package com.nexordem.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.nexordem.entidade.Usuario;
import com.nexordem.exceptions.AcessoNegadoException;

public final class UsuarioLogadoUtil {

    private UsuarioLogadoUtil() {
    }

    public static Usuario getUsuarioLogado() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Usuario usuario) {
            return usuario;
        }
        throw new AcessoNegadoException("Usuário não autenticado.");
    }
}
