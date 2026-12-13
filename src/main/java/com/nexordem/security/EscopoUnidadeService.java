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
 * Aplica o escopo por empresa e por unidade no backend.
 * <ul>
 * <li>SUPER_ADMIN (administrador da empresa): todas as unidades da empresa dele, nunca as de outra.</li>
 * <li>Demais perfis: unidades vinculadas ao usuario (sempre da empresa dele); quem e gestor de uma SEDE tambem
 * acessa as subsecoes ligadas a ela.</li>
 * <li>ADMIN_MASTER e usuario sem empresa: nenhuma unidade.</li>
 * </ul>
 * O escopo nunca e "sem restricao": {@link #unidadesPermitidas()} sempre devolve um conjunto.
 */
@Service
@RequiredArgsConstructor
public class EscopoUnidadeService {

    private final UsuarioRepository usuarioRepository;
    private final UnidadeRepository unidadeRepository;

    public Usuario usuarioLogado() {
        return UsuarioLogadoUtil.getUsuarioLogado();
    }

    /** Administrador da empresa (o SUPER_ADMIN de antes do hub, agora limitado a empresa dele). */
    public boolean isSuperAdmin() {
        return usuarioLogado().getPerfil() == Perfil.SUPER_ADMIN;
    }

    /** Empresa do usuario logado; nula so para o administrador master. */
    public Long empresaId() {
        Usuario u = usuarioLogado();
        return u.getEmpresa() == null ? null : u.getEmpresa().getId();
    }

    /** Empresa do usuario logado; recusa quem nao pertence a uma empresa. */
    public Long exigirEmpresaId() {
        Long id = empresaId();
        if (id == null) {
            throw new AcessoNegadoException("Somente usuários de uma empresa fazem esta operação.");
        }
        return id;
    }

    /** Unidades vinculadas diretamente ao usuario logado. */
    public Set<Long> unidadesVinculadas() {
        return usuarioRepository.findIdsUnidades(usuarioLogado().getId());
    }

    /**
     * Ids das unidades permitidas. Sempre presente (o Optional ficou por compatibilidade com quem chama): o
     * administrador da empresa recebe todas as unidades da empresa dele.
     */
    public Optional<Set<Long>> unidadesPermitidas() {
        Long empresa = empresaId();
        if (empresa == null) {
            return Optional.of(Set.of());
        }
        if (isSuperAdmin()) {
            return Optional.of(unidadeRepository.findIdsDaEmpresa(empresa));
        }
        Set<Long> vinculadas = unidadesVinculadas();
        Set<Long> permitidas = new HashSet<>(vinculadas);
        if (!vinculadas.isEmpty()) {
            permitidas.addAll(unidadeRepository.findIdsFilhas(vinculadas));
        }
        // defesa extra: nunca uma unidade de outra empresa, mesmo que o vinculo exista por engano
        permitidas.retainAll(unidadeRepository.findIdsDaEmpresa(empresa));
        return Optional.of(permitidas);
    }

    /** Ids das unidades permitidas (o mesmo que {@link #unidadesPermitidas()}, sem o Optional). */
    public Set<Long> idsPermitidos() {
        return unidadesPermitidas().orElseThrow();
    }

    public boolean podeAcessar(Long unidadeId) {
        return unidadeId != null && idsPermitidos().contains(unidadeId);
    }

    public void verificarAcesso(Long unidadeId) {
        if (!podeAcessar(unidadeId)) {
            throw new AcessoNegadoException("Você não tem acesso a esta unidade.");
        }
    }

    /** Administrador da empresa (sede da empresa dele) ou gestor vinculado a uma SEDE informada. */
    public boolean isGestorDaSede(Long sedeId) {
        if (isSuperAdmin()) {
            return podeAcessar(sedeId);
        }
        return usuarioLogado().getPerfil() == Perfil.GESTOR
                && unidadesVinculadas().contains(sedeId)
                && podeAcessar(sedeId)
                && unidadeRepository.findById(sedeId).map(u -> u.getTipo() == TipoUnidade.SEDE).orElse(false);
    }
}
