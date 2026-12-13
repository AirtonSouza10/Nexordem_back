package com.nexordem.mailing.service;

import java.util.EnumSet;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.Perfil;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.security.EscopoUnidadeService;

import lombok.RequiredArgsConstructor;

/**
 * Quem usa o Mailing: SUPER_ADMIN (todas as unidades), GESTOR e MARKETING (as suas unidades, com as
 * subsecoes da sede). Operacoes sensiveis (remover da supressao, remetentes) ficam com SUPER_ADMIN e GESTOR.
 */
@Service
@RequiredArgsConstructor
public class MailingAcessoService {

    private static final Set<Perfil> MAILING = EnumSet.of(Perfil.SUPER_ADMIN, Perfil.GESTOR, Perfil.MARKETING);
    private static final Set<Perfil> GESTAO = EnumSet.of(Perfil.SUPER_ADMIN, Perfil.GESTOR);

    private final EscopoUnidadeService escopo;

    public Usuario usuario() {
        return escopo.usuarioLogado();
    }

    public Long usuarioId() {
        return usuario().getId();
    }

    /** Empresa do usuario logado (recusa quem nao pertence a uma empresa). */
    public Long empresaId() {
        return escopo.exigirEmpresaId();
    }

    public boolean isSuperAdmin() {
        return escopo.isSuperAdmin();
    }

    /** Exige perfil do mailing (sem unidade: para itens globais, como os templates de fabrica). */
    public void exigirPerfil() {
        if (!MAILING.contains(usuario().getPerfil())) {
            throw new AcessoNegadoException("Seu perfil não tem acesso ao Mailing.");
        }
    }

    public boolean isGestao() {
        return GESTAO.contains(usuario().getPerfil());
    }

    /** Exige perfil do mailing e acesso a unidade. */
    public void exigir(Long unidadeId) {
        if (unidadeId == null) {
            throw new NegocioException("UNIDADE_OBRIGATORIA", "Informe a unidade.");
        }
        if (!MAILING.contains(usuario().getPerfil())) {
            throw new AcessoNegadoException("Seu perfil não tem acesso ao Mailing.");
        }
        escopo.verificarAcesso(unidadeId);
    }

    /** Exige SUPER_ADMIN ou GESTOR com acesso a unidade. */
    public void exigirGestao(Long unidadeId) {
        exigir(unidadeId);
        if (!GESTAO.contains(usuario().getPerfil())) {
            throw new AcessoNegadoException("Somente gestores podem fazer esta operação.");
        }
    }
}
