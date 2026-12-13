package com.nexordem.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.RegraDescontoDTO;
import com.nexordem.dto.RegraDescontoRequestDTO;
import com.nexordem.entidade.CategoriaParticipante;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.RegraDesconto;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoDesconto;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.preco.CalculadoraPreco;
import com.nexordem.repository.ComissaoRepository;
import com.nexordem.repository.RegraDescontoRepository;
import com.nexordem.hub.EmpresaDaUnidade;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.utils.CpfUtils;

import lombok.RequiredArgsConstructor;

/**
 * Regras de desconto do evento e modelos reaproveitaveis. Modelos do sistema todo (sem unidade) sao do
 * SUPER_ADMIN; modelos de uma unidade, dos gestores com essa unidade no escopo. Um modelo e copiado para o
 * evento pela acao "importar" (a copia e independente: mudar o modelo nao muda eventos ja configurados).
 */
@Service
@RequiredArgsConstructor
public class RegraDescontoService {

    private static final String ENTIDADE = "RegraDesconto";
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final RegraDescontoRepository repository;
    private final EventoService eventoService;
    private final CategoriaParticipanteService categoriaService;
    private final ComissaoRepository comissaoRepository;
    private final UnidadeRepository unidadeRepository;
    private final EventoAcessoService acesso;
    private final EscopoUnidadeService escopo;
    private final AuditoriaService auditoria;
    private final EmpresaDaUnidade empresaDaUnidade;

    // ---------------------------- regras do evento ----------------------------

    @Transactional(readOnly = true)
    public List<RegraDescontoDTO> listarDoEvento(Long eventoId) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(evento);
        return repository.listarDoEvento(eventoId).stream().map(RegraDescontoService::toDTO).toList();
    }

    @Transactional
    public RegraDescontoDTO criarNoEvento(Long eventoId, RegraDescontoRequestDTO dto) {
        Evento evento = editavel(eventoId);
        RegraDesconto r = new RegraDesconto();
        r.setEvento(evento);
        r.setUnidade(evento.getUnidade());
        r.setEmpresaId(empresaDaUnidade.id(evento.getUnidade().getId()));
        preencher(r, dto, evento.getUnidade(), true);
        validarCupomNoEvento(evento.getId(), r.getCodigoCupom(), null);
        repository.saveAndFlush(r);
        RegraDescontoDTO resposta = toDTO(r);
        auditoria.registrar(ENTIDADE, r.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public RegraDescontoDTO atualizarNoEvento(Long eventoId, Long id, RegraDescontoRequestDTO dto) {
        Evento evento = editavel(eventoId);
        RegraDesconto r = doEvento(eventoId, id);
        RegraDescontoDTO antes = toDTO(r);
        preencher(r, dto, evento.getUnidade(), true);
        validarCupomNoEvento(eventoId, r.getCodigoCupom(), id);
        repository.saveAndFlush(r);
        RegraDescontoDTO depois = toDTO(r);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    /** Regra ja usada em inscricoes nao pode ser excluida (o historico aponta para ela): inative. */
    @Transactional
    public void excluirDoEvento(Long eventoId, Long id) {
        editavel(eventoId);
        excluir(doEvento(eventoId, id));
    }

    /** Modelos que podem ser importados para o evento: do sistema todo e da unidade do evento. */
    @Transactional(readOnly = true)
    public List<RegraDescontoDTO> modelosParaEvento(Long eventoId) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirGestao(evento);
        return repository.listarModelos(empresaDaUnidade.id(evento.getUnidade().getId()),
                Set.of(evento.getUnidade().getId())).stream()
                .map(RegraDescontoService::toDTO).toList();
    }

    @Transactional
    public List<RegraDescontoDTO> importar(Long eventoId, List<Long> regraIds) {
        Evento evento = editavel(eventoId);
        Long empresaId = empresaDaUnidade.id(evento.getUnidade().getId());
        List<RegraDescontoDTO> criadas = new ArrayList<>();
        for (Long id : new TreeSet<>(regraIds)) {
            RegraDesconto modelo = repository.findById(id).filter(m -> m.getEvento() == null)
                    .filter(m -> m.getEmpresaId().equals(empresaId))
                    .filter(m -> m.getUnidade() == null || m.getUnidade().getId().equals(evento.getUnidade().getId()))
                    .orElseThrow(() -> new NegocioException("MODELO_INVALIDO",
                            "Regra modelo " + id + " não encontrada para a unidade deste evento."));
            validarCupomNoEvento(eventoId, modelo.getCodigoCupom(), null);
            RegraDesconto copia = copiar(modelo, evento);
            repository.saveAndFlush(copia);
            RegraDescontoDTO dto = toDTO(copia);
            auditoria.registrar(ENTIDADE, copia.getId(), AcaoAuditoria.CRIACAO, null, dto);
            criadas.add(dto);
        }
        return criadas;
    }

    // ---------------------------- modelos ----------------------------

    @Transactional(readOnly = true)
    public List<RegraDescontoDTO> listarModelos() {
        exigirGestorOuAdmin();
        Long empresaId = escopo.exigirEmpresaId();
        List<RegraDesconto> lista = repository.listarModelos(empresaId, escopo.idsPermitidos());
        return lista.stream().map(RegraDescontoService::toDTO).toList();
    }

    @Transactional
    public RegraDescontoDTO criarModelo(RegraDescontoRequestDTO dto) {
        Unidade unidade = unidadeDoModelo(dto.unidadeId());
        RegraDesconto r = new RegraDesconto();
        r.setEmpresaId(escopo.exigirEmpresaId());
        r.setUnidade(unidade);
        preencher(r, dto, unidade, false);
        repository.saveAndFlush(r);
        RegraDescontoDTO resposta = toDTO(r);
        auditoria.registrar(ENTIDADE, r.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public RegraDescontoDTO atualizarModelo(Long id, RegraDescontoRequestDTO dto) {
        RegraDesconto r = modelo(id);
        exigirEdicaoModelo(r.getUnidade());
        Unidade unidade = unidadeDoModelo(dto.unidadeId());
        RegraDescontoDTO antes = toDTO(r);
        r.setUnidade(unidade);
        preencher(r, dto, unidade, false);
        repository.saveAndFlush(r);
        RegraDescontoDTO depois = toDTO(r);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public void excluirModelo(Long id) {
        RegraDesconto r = modelo(id);
        exigirEdicaoModelo(r.getUnidade());
        excluir(r);
    }

    // ---------------------------- copia ----------------------------

    /** Copia independente da regra para outro evento, com usos zerados (duplicar evento e importar modelo). */
    public static RegraDesconto copiar(RegraDesconto o, Evento destino) {
        RegraDesconto n = new RegraDesconto();
        n.setEvento(destino);
        n.setUnidade(destino.getUnidade());
        n.setEmpresaId(o.getEmpresaId()); // so se copia dentro da mesma empresa
        n.setNome(o.getNome());
        n.setTipo(o.getTipo());
        n.setValor(o.getValor());
        n.setCriterio(o.getCriterio());
        n.setCategoria(o.getCategoria());
        n.setCodigoCupom(o.getCodigoCupom());
        n.setComissao(o.getComissao());
        n.setLimiteUsos(o.getLimiteUsos());
        n.setUsosRealizados(0);
        n.setInicioVigencia(o.getInicioVigencia());
        n.setFimVigencia(o.getFimVigencia());
        n.setExigeComprovante(o.isExigeComprovante());
        n.setCumulativa(o.isCumulativa());
        n.setPrioridade(o.getPrioridade());
        n.setAtivo(o.isAtivo());
        n.getCpfs().addAll(o.getCpfs());
        return n;
    }

    // ------------------------------------------------------------------

    private void excluir(RegraDesconto r) {
        if (r.getUsosRealizados() > 0) {
            throw new NegocioException("REGRA_EM_USO",
                    "Esta regra já foi usada em inscrições e não pode ser excluída. Inative-a.");
        }
        RegraDescontoDTO antes = toDTO(r);
        Long id = r.getId();
        repository.delete(r);
        repository.flush();
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    private Evento editavel(Long eventoId) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirGestao(evento);
        if (evento.getStatus().isEncerrado()) {
            throw new NegocioException("EVENTO_ENCERRADO",
                    "Os preços de eventos finalizados ou cancelados não podem ser alterados.");
        }
        return evento;
    }

    private RegraDesconto doEvento(Long eventoId, Long id) {
        return repository.findById(id).filter(r -> r.getEvento() != null && r.getEvento().getId().equals(eventoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Regra de desconto", id));
    }

    private RegraDesconto modelo(Long id) {
        exigirGestorOuAdmin();
        RegraDesconto r = repository.findById(id).filter(m -> m.getEvento() == null)
                .filter(m -> m.getEmpresaId().equals(escopo.exigirEmpresaId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Regra de desconto", id));
        if (r.getUnidade() != null && !escopo.podeAcessar(r.getUnidade().getId())) {
            throw new RecursoNaoEncontradoException("Regra de desconto", id);
        }
        return r;
    }

    private void exigirGestorOuAdmin() {
        Perfil p = escopo.usuarioLogado().getPerfil();
        if (p != Perfil.SUPER_ADMIN && p != Perfil.GESTOR) {
            throw new AcessoNegadoException("Apenas administradores e gestores mantêm descontos padrão.");
        }
    }

    private void exigirEdicaoModelo(Unidade unidade) {
        exigirGestorOuAdmin();
        if (unidade == null && !escopo.isSuperAdmin()) {
            throw new AcessoNegadoException("Só o administrador da empresa altera os descontos padrão gerais.");
        }
        if (unidade != null) {
            escopo.verificarAcesso(unidade.getId());
        }
    }

    private Unidade unidadeDoModelo(Long unidadeId) {
        if (unidadeId == null) {
            exigirEdicaoModelo(null);
            return null;
        }
        Unidade u = unidadeRepository.findById(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId));
        exigirEdicaoModelo(u);
        return u;
    }

    private void validarCupomNoEvento(Long eventoId, String cupom, Long id) {
        if (cupom != null && repository.cupomEmUso(eventoId, cupom, id)) {
            throw new NegocioException("CUPOM_DUPLICADO", "O cupom " + cupom + " já existe neste evento.");
        }
    }

    /**
     * Valida e copia os campos. Campos que o tipo/criterio nao usam sao limpos, para a regra nunca ficar
     * ambigua.
     */
    private void preencher(RegraDesconto r, RegraDescontoRequestDTO dto, Unidade unidade, boolean doEvento) {
        if (dto.inicioVigencia() != null && dto.fimVigencia() != null
                && !dto.fimVigencia().isAfter(dto.inicioVigencia())) {
            throw new NegocioException("DATAS_INVALIDAS", "O fim da vigência deve ser depois do início.");
        }
        // valor
        if (dto.tipo() == TipoDesconto.ISENCAO) {
            r.setValor(null);
        } else if (dto.valor() == null) {
            throw new NegocioException("VALOR_OBRIGATORIO", "Informe o valor do desconto.");
        } else if (dto.tipo() == TipoDesconto.PERCENTUAL && dto.valor().compareTo(CEM) > 0) {
            throw new NegocioException("PERCENTUAL_INVALIDO", "O percentual deve ser de 0,01 a 100.");
        } else {
            r.setValor(dto.valor());
        }

        // criterio
        CategoriaParticipante categoria = null;
        String cupom = null;
        Comissao comissao = null;
        Set<String> cpfs = new TreeSet<>();
        switch (dto.criterio()) {
            case CATEGORIA -> {
                if (dto.categoriaId() == null) {
                    throw new NegocioException("CATEGORIA_OBRIGATORIA", "Escolha a categoria.");
                }
                boolean mesma = r.getCategoria() != null && r.getCategoria().getId().equals(dto.categoriaId());
                categoria = mesma ? r.getCategoria() : categoriaService.ativa(r.getEmpresaId(), dto.categoriaId());
            }
            case CUPOM -> {
                cupom = CalculadoraPreco.normalizarCupom(dto.codigoCupom());
                if (cupom == null) {
                    throw new NegocioException("CUPOM_OBRIGATORIO", "Informe o código do cupom.");
                }
            }
            case MEMBRO_COMISSAO -> {
                if (dto.comissaoId() != null) {
                    comissao = comissaoRepository.findById(dto.comissaoId())
                            .orElseThrow(() -> new RecursoNaoEncontradoException("Comissão", dto.comissaoId()));
                    if (unidade == null) {
                        throw new NegocioException("COMISSAO_SEM_UNIDADE",
                                "Descontos padrão do sistema todo valem para qualquer comissão: deixe a comissão em branco.");
                    }
                    if (!comissao.getUnidade().getId().equals(unidade.getId())) {
                        throw new NegocioException("COMISSAO_OUTRA_UNIDADE",
                                "A comissão precisa ser da mesma unidade " + (doEvento ? "do evento." : "da regra."));
                    }
                }
            }
            case LISTA_CPF -> {
                List<String> invalidos = new ArrayList<>();
                for (String c : dto.cpfs() == null ? List.<String>of() : dto.cpfs()) {
                    if (c == null || c.isBlank()) {
                        continue;
                    }
                    if (CpfUtils.isValido(c)) {
                        cpfs.add(CpfUtils.normalizar(c));
                    } else {
                        invalidos.add(c.trim());
                    }
                }
                if (!invalidos.isEmpty()) {
                    throw new NegocioException("CPF_INVALIDO", "CPFs inválidos: "
                            + String.join(", ", invalidos.subList(0, Math.min(10, invalidos.size())))
                            + (invalidos.size() > 10 ? " e mais " + (invalidos.size() - 10) : "") + ".");
                }
                if (cpfs.isEmpty()) {
                    throw new NegocioException("CPFS_OBRIGATORIOS", "Informe ao menos um CPF.");
                }
            }
            case PRIMEIROS_N -> {
                if (dto.limiteUsos() == null) {
                    throw new NegocioException("LIMITE_OBRIGATORIO", "Informe quantas inscrições recebem o desconto.");
                }
            }
        }
        if (dto.limiteUsos() != null && dto.limiteUsos() < r.getUsosRealizados()) {
            throw new NegocioException("LIMITE_ABAIXO_USOS",
                    "Esta regra já foi usada " + r.getUsosRealizados() + " vezes: o limite não pode ser menor.");
        }

        r.setNome(dto.nome().trim());
        r.setTipo(dto.tipo());
        r.setCriterio(dto.criterio());
        r.setCategoria(categoria);
        r.setCodigoCupom(cupom);
        r.setComissao(comissao);
        r.getCpfs().clear();
        r.getCpfs().addAll(cpfs);
        r.setLimiteUsos(dto.limiteUsos());
        r.setInicioVigencia(dto.inicioVigencia());
        r.setFimVigencia(dto.fimVigencia());
        r.setExigeComprovante(Boolean.TRUE.equals(dto.exigeComprovante()));
        r.setCumulativa(dto.tipo() != TipoDesconto.ISENCAO && Boolean.TRUE.equals(dto.cumulativa()));
        r.setPrioridade(dto.prioridade() == null ? 0 : dto.prioridade());
        r.setAtivo(!Boolean.FALSE.equals(dto.ativo()));
    }

    public static RegraDescontoDTO toDTO(RegraDesconto r) {
        return new RegraDescontoDTO(r.getId(), r.getEvento() == null ? null : r.getEvento().getId(),
                r.getUnidade() == null ? null : r.getUnidade().getId(),
                r.getUnidade() == null ? null : r.getUnidade().getNome(), r.getNome(), r.getTipo(), r.getValor(),
                r.getCriterio(), r.getCategoria() == null ? null : r.getCategoria().getId(),
                r.getCategoria() == null ? null : r.getCategoria().getNome(), r.getCodigoCupom(),
                r.getComissao() == null ? null : r.getComissao().getId(),
                r.getComissao() == null ? null : r.getComissao().getNome(), r.getLimiteUsos(), r.getUsosRealizados(),
                r.getInicioVigencia(), r.getFimVigencia(), r.isExigeComprovante(), r.isCumulativa(),
                r.getPrioridade(), r.isAtivo(), List.copyOf(new TreeSet<>(r.getCpfs())));
    }
}
