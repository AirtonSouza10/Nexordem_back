package com.nexordem.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.certificado.ContextoCertificado;
import com.nexordem.dto.ComissoesPosseDTO;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoComissaoPosse;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.VinculoComissao;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.ComissaoRepository;
import com.nexordem.repository.InscricaoComissaoPosseRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.VinculoComissaoRepository;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.security.UsuarioLogadoUtil;

import lombok.RequiredArgsConstructor;

/**
 * Comissoes em que cada inscrito toma posse (termo de posse). So aceita comissao da unidade do evento; comissao de
 * outra empresa responde 404, como o resto do hub.
 */
@Service
@RequiredArgsConstructor
public class ComissaoPosseService {

    static final String ENTIDADE = "InscricaoComissaoPosse";

    private final InscricaoComissaoPosseRepository repository;
    private final InscricaoEventoRepository inscricoes;
    private final ComissaoRepository comissoes;
    private final VinculoComissaoRepository vinculos;
    private final EventoService eventos;
    private final EventoAcessoService acesso;
    private final AuditoriaService auditoria;
    private final com.nexordem.hub.EmpresaDaUnidade empresaDaUnidade;

    @Transactional(readOnly = true)
    public ComissoesPosseDTO listar(Long eventoId, Long inscricaoId) {
        Evento e = eventos.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        InscricaoEvento i = inscricao(e, inscricaoId);
        return dto(e, i);
    }

    @Transactional
    public ComissoesPosseDTO adicionar(Long eventoId, Long inscricaoId, Long comissaoId) {
        Evento e = eventos.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        InscricaoEvento i = inscricao(e, inscricaoId);
        Comissao c = daUnidadeDoEvento(e, comissaoId);
        if (!c.isAtivo()) {
            throw new NegocioException("COMISSAO_INATIVA", "Esta comissão está inativa.");
        }
        if (!repository.existsByInscricaoIdAndComissaoId(i.getId(), c.getId())) {
            InscricaoComissaoPosse x = repository.saveAndFlush(new InscricaoComissaoPosse(i, c, usuario()));
            auditoria.registrar(ENTIDADE, x.getId(), AcaoAuditoria.CRIACAO, null, auditavel(i, c));
        }
        return dto(e, i);
    }

    @Transactional
    public ComissoesPosseDTO remover(Long eventoId, Long inscricaoId, Long comissaoId) {
        Evento e = eventos.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        InscricaoEvento i = inscricao(e, inscricaoId);
        InscricaoComissaoPosse x = repository.findByInscricaoIdAndComissaoId(i.getId(), comissaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Comissão da posse", comissaoId));
        auditoria.registrar(ENTIDADE, x.getId(), AcaoAuditoria.EXCLUSAO, auditavel(i, x.getComissao()), null);
        repository.delete(x);
        repository.flush();
        return dto(e, i);
    }

    /** Inscricao em lote da comissao: acrescenta a comissao (sem repetir), na transacao de quem chama. */
    public boolean vincular(InscricaoEvento i, Comissao c, Long usuarioId) {
        if (repository.existsByInscricaoIdAndComissaoId(i.getId(), c.getId())) {
            return false;
        }
        InscricaoComissaoPosse x = repository.saveAndFlush(new InscricaoComissaoPosse(i, c, usuarioId));
        auditoria.registrar(ENTIDADE, x.getId(), AcaoAuditoria.CRIACAO, null, auditavel(i, c));
        return true;
    }

    /**
     * Comissao da unidade do evento. De outra empresa: 404 (nem se sabe que existe). Da mesma empresa, mas de
     * outra unidade: 422.
     */
    @Transactional(readOnly = true)
    public Comissao daUnidadeDoEvento(Evento e, Long comissaoId) {
        Long empresaDoEvento = empresaDaUnidade.id(e.getUnidade().getId());
        Comissao c = comissoes.findById(comissaoId)
                .filter(x -> Objects.equals(empresaDaUnidade.id(x.getUnidade().getId()), empresaDoEvento))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Comissão", comissaoId));
        if (!c.getUnidade().getId().equals(e.getUnidade().getId())) {
            throw new NegocioException("COMISSAO_INVALIDA", "Escolha uma comissão da mesma unidade do evento.");
        }
        return c;
    }

    /** Cargo da pessoa na comissao (vinculo aprovado), em texto; vazio sem vinculo. */
    public String cargo(Long pessoaId, Long comissaoId) {
        return vinculos.findByPessoaIdAndComissaoId(pessoaId, comissaoId)
                .filter(v -> v.getStatus() == StatusVinculo.APROVADO)
                .map(v -> ContextoCertificado.cargoPosse(v.getCargo())).orElse("");
    }

    private ComissoesPosseDTO dto(Evento e, InscricaoEvento i) {
        Map<Long, VinculoComissao> aprovados = new HashMap<>();
        for (VinculoComissao v : vinculos.findByPessoaComComissao(i.getPessoa().getId())) {
            if (v.getStatus() == StatusVinculo.APROVADO
                    && v.getComissao().getUnidade().getId().equals(e.getUnidade().getId())) {
                aprovados.put(v.getComissao().getId(), v);
            }
        }
        List<ComissoesPosseDTO.Item> selecionadas = new ArrayList<>();
        for (InscricaoComissaoPosse x : repository.daInscricao(i.getId())) {
            selecionadas.add(item(x.getComissao(), aprovados.get(x.getComissao().getId())));
        }
        List<ComissoesPosseDTO.Item> opcoes = new ArrayList<>();
        for (Comissao c : comissoes.findByUnidadeIdAndAtivoTrueOrderByNomeAsc(e.getUnidade().getId())) {
            opcoes.add(item(c, aprovados.get(c.getId())));
        }
        return new ComissoesPosseDTO(selecionadas, opcoes);
    }

    private static ComissoesPosseDTO.Item item(Comissao c, VinculoComissao v) {
        return new ComissoesPosseDTO.Item(c.getId(), c.getNome(),
                v == null ? "" : ContextoCertificado.cargoPosse(v.getCargo()), v != null);
    }

    private InscricaoEvento inscricao(Evento e, Long inscricaoId) {
        return inscricoes.findById(inscricaoId).filter(i -> i.getEvento().getId().equals(e.getId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Inscrição", inscricaoId));
    }

    private static Map<String, Object> auditavel(InscricaoEvento i, Comissao c) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("inscricao", i.getCodigo());
        m.put("pessoa", i.getPessoa().getNomeCompleto());
        m.put("comissaoId", c.getId());
        m.put("comissao", c.getNome());
        return m;
    }

    private static Long usuario() {
        var u = UsuarioLogadoUtil.getUsuarioLogado();
        return u == null ? null : u.getId();
    }
}
