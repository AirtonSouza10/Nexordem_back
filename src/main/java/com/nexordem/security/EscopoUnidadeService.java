package com.nexordem.security;

import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.repository.UsuarioRepository;

import lombok.RequiredArgsConstructor;

/**
 * Aplica o escopo por unidade no backend: SUPER_ADMIN ve tudo; demais perfis so as unidades vinculadas.
 */
@Service
@RequiredArgsConstructor
public class EscopoUnidadeService {

    private final UsuarioRepository usuarioRepository;

    public boolean isSuperAdmin() {
        return UsuarioLogadoUtil.getUsuarioLogado().getPerfil() == Perfil.SUPER_ADMIN;
    }

    /** Vazio = sem restricao (SUPER_ADMIN). Caso contrario, ids das unidades permitidas. */
    public Optional<Set<Long>> unidadesPermitidas() {
        Usuario usuario = UsuarioLogadoUtil.getUsuarioLogado();
        if (usuario.getPerfil() == Perfil.SUPER_ADMIN) {
            return Optional.empty();
        }
        return Optional.of(usuarioRepository.findIdsUnidades(usuario.getId()));
    }

    public boolean podeAcessar(Long unidadeId) {
        return unidadesPermitidas().map(ids -> ids.contains(unidadeId)).orElse(true);
    }

    public void verificarAcesso(Long unidadeId) {
        if (!podeAcessar(unidadeId)) {
            throw new AcessoNegadoException("Você não tem acesso a esta unidade.");
        }
    }
}
