package com.nexordem.security;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;

import lombok.RequiredArgsConstructor;

/**
 * Aplica o escopo por unidade no backend.
 * <ul>
 * <li>SUPER_ADMIN: sem restricao.</li>
 * <li>Demais perfis: unidades vinculadas ao usuario; quem e gestor de uma SEDE
 * tambem acessa as subsecoes ligadas a ela.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class EscopoUnidadeService {

    private final UsuarioRepository usuarioRepository;
    private final UnidadeRepository unidadeRepository;

    public Usuario usuarioLogado() {
        return UsuarioLogadoUtil.getUsuarioLogado();
    }

    public boolean isSuperAdmin() {
        return usuarioLogado().getPerfil() == Perfil.SUPER_ADMIN;
    }

    /** Unidades vinculadas diretamente ao usuario logado. */
    public Set<Long> unidadesVinculadas() {
        return usuarioRepository.findIdsUnidades(usuarioLogado().getId());
    }

    /** Vazio = sem restricao (SUPER_ADMIN). Caso contrario, ids das unidades permitidas. */
    public Optional<Set<Long>> unidadesPermitidas() {
        if (isSuperAdmin()) {
            return Optional.empty();
        }
        Set<Long> vinculadas = unidadesVinculadas();
        Set<Long> permitidas = new HashSet<>(vinculadas);
        if (!vinculadas.isEmpty()) {
            permitidas.addAll(unidadeRepository.findIdsFilhas(vinculadas));
        }
        return Optional.of(permitidas);
    }

    public boolean podeAcessar(Long unidadeId) {
        return unidadesPermitidas().map(ids -> ids.contains(unidadeId)).orElse(true);
    }

    public void verificarAcesso(Long unidadeId) {
        if (!podeAcessar(unidadeId)) {
            throw new AcessoNegadoException("Você não tem acesso a esta unidade.");
        }
    }

    /** SUPER_ADMIN ou gestor vinculado a uma SEDE informada. */
    public boolean isGestorDaSede(Long sedeId) {
        if (isSuperAdmin()) {
            return true;
        }
        return usuarioLogado().getPerfil() == Perfil.GESTOR
                && unidadesVinculadas().contains(sedeId)
                && unidadeRepository.findById(sedeId).map(u -> u.getTipo() == TipoUnidade.SEDE).orElse(false);
    }
}
