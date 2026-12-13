package com.nexordem.security;

import java.util.Set;

import org.springframework.stereotype.Service;

import com.nexordem.hub.EmpresaDaUnidade;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.FuncaoEquipe;
import com.nexordem.enumerator.PapelEvento;
import com.nexordem.enumerator.Perfil;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.repository.EquipeEventoRepository;

import lombok.RequiredArgsConstructor;

/**
 * Permissoes por evento, sempre verificadas no backend:
 * <ul>
 * <li>GESTAO: administrador da empresa do evento, ou GESTOR com a unidade do evento no seu escopo. Pode tudo no
 * evento.</li>
 * <li>Ninguem de outra empresa tem papel no evento, nem estando na equipe.</li>
 * <li>ORGANIZADOR: usuario ligado ao evento como organizador. Inscricoes, presenca, certificados e e-mails.</li>
 * <li>CHECKIN: usuario ligado ao evento como check-in. Apenas o check-in.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class EventoAcessoService {

    private final EscopoUnidadeService escopo;
    private final EmpresaDaUnidade empresaDaUnidade;
    private final EquipeEventoRepository equipeRepository;

    /** Papel do usuario logado no evento; nulo se nao tem acesso. */
    public PapelEvento papel(Evento evento) {
        Usuario u = escopo.usuarioLogado();
        Long empresaDoEvento = empresaDaUnidade.id(evento.getUnidade().getId());
        if (u.getEmpresa() == null || !u.getEmpresa().getId().equals(empresaDoEvento)) {
            return null; // evento de outra empresa (ou administrador master): nenhum acesso
        }
        if ((u.getPerfil() == Perfil.SUPER_ADMIN || u.getPerfil() == Perfil.GESTOR)
                && escopo.podeAcessar(evento.getUnidade().getId())) {
            return PapelEvento.GESTAO;
        }
        Set<FuncaoEquipe> funcoes = equipeRepository.funcoesDoUsuario(evento.getId(), u.getId());
        if (funcoes.contains(FuncaoEquipe.ORGANIZADOR)) {
            return PapelEvento.ORGANIZADOR;
        }
        if (funcoes.contains(FuncaoEquipe.CHECKIN)) {
            return PapelEvento.CHECKIN;
        }
        return null;
    }

    /** Dados do evento, programacao, equipe, precos, publicacao. */
    public PapelEvento exigirGestao(Evento evento) {
        return exigir(evento, PapelEvento.GESTAO);
    }

    /** Inscricoes, presenca, certificados e e-mails. */
    public PapelEvento exigirOrganizacao(Evento evento) {
        return exigir(evento, PapelEvento.ORGANIZADOR);
    }

    /** Ver o evento e fazer check-in. */
    public PapelEvento exigirCheckin(Evento evento) {
        return exigir(evento, PapelEvento.CHECKIN);
    }

    private PapelEvento exigir(Evento evento, PapelEvento minimo) {
        PapelEvento papel = papel(evento);
        if (papel == null || !papel.inclui(minimo)) {
            throw new AcessoNegadoException("Você não tem acesso a esta operação neste evento.");
        }
        return papel;
    }
}
