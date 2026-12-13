package com.nexordem.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.hub.EmpresaDaUnidade;
import com.nexordem.hub.EmpresaDaAcaoPublica;
import com.nexordem.dto.ConsultaInscricaoDTO;
import com.nexordem.dto.EventoPublicoDTO;
import com.nexordem.dto.EventoPublicoResumoDTO;
import com.nexordem.dto.InscricaoPublicaEventoDTO;
import com.nexordem.dto.MinhaInscricaoDTO;
import com.nexordem.dto.ResultadoPrecoDTO;
import com.nexordem.dto.SimulacaoPublicaDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.CategoriaParticipante;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.LoteIngresso;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.RegraDesconto;
import com.nexordem.enumerator.CriterioDesconto;
import com.nexordem.enumerator.OrigemInscricao;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.preco.CalculadoraPreco;
import com.nexordem.repository.EquipeEventoRepository;
import com.nexordem.repository.EventoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.LoteIngressoRepository;
import com.nexordem.repository.PagamentoRepository;
import com.nexordem.repository.RegraDescontoRepository;
import com.nexordem.repository.SessaoEventoRepository;
import com.nexordem.utils.CpfUtils;

import lombok.RequiredArgsConstructor;

/** Area publica dos eventos (sem login): pagina, simulacao, inscricao e "minha inscricao". */
@Service
@RequiredArgsConstructor
public class InscricaoPublicaEventoService {

    private static final Set<StatusEvento> VISIVEIS = Set.of(StatusEvento.PUBLICADO,
            StatusEvento.INSCRICOES_ENCERRADAS, StatusEvento.EM_ANDAMENTO, StatusEvento.FINALIZADO,
            StatusEvento.CANCELADO);
    private static final Set<StatusEvento> NA_AGENDA = Set.of(StatusEvento.PUBLICADO,
            StatusEvento.INSCRICOES_ENCERRADAS, StatusEvento.EM_ANDAMENTO);

    private final EventoRepository eventoRepository;
    private final EmpresaDaUnidade empresaDaUnidade;
    private final SessaoEventoRepository sessaoRepository;
    private final EquipeEventoRepository equipeRepository;
    private final LoteIngressoRepository loteRepository;
    private final RegraDescontoRepository regraRepository;
    private final InscricaoEventoRepository inscricaoRepository;
    private final PagamentoRepository pagamentoRepository;
    private final InscricaoEventoService inscricoes;
    private final PagamentoEventoService pagamentos;
    private final CalculadoraPrecoService calculadora;
    private final CategoriaParticipanteService categorias;
    private final ParticipanteEventoService participantes;
    private final PerguntaFormularioService perguntas;
    private final ArquivoService arquivos;
    private final CaptchaService captcha;

    // ---------------------------- pagina ----------------------------

    @Transactional(readOnly = true)
    public List<EventoPublicoResumoDTO> agenda(Long empresaId, Long unidadeId) {
        LocalDateTime agora = LocalDateTime.now();
        Specification<Evento> spec = (r, q, cb) -> cb.and(r.get("status").in(NA_AGENDA), cb.isTrue(r.get("publico")),
                cb.greaterThanOrEqualTo(r.get("dataFim"), agora),
                cb.equal(r.get("unidade").get("empresa").get("id"), empresaId));
        if (unidadeId != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("unidade").get("id"), unidadeId));
        }
        return eventoRepository.findAll(spec, Sort.by("dataInicio", "id")).stream().map(e -> {
            CalculadoraPreco.Lote lote = loteAtual(e, agora);
            return new EventoPublicoResumoDTO(e.getSlug(), e.getTitulo(), e.getTipo(), e.getModalidade(),
                    e.getStatus(), e.getDataInicio(), e.getDataFim(), e.getLocal(), e.getUnidade().getNome(),
                    e.getComissao() == null ? null : e.getComissao().getNome(), e.isGratuito(),
                    e.isGratuito() ? null : lote != null ? lote.valor() : e.getValorBase(),
                    ArquivoService.urlPublica(e.getBanner()), situacao(e, agora) == null);
        }).toList();
    }

    /** Evento no formato iCalendar (botao "Adicionar a agenda"). */
    @Transactional(readOnly = true)
    public String agenda(String slug, String linkPagina) {
        return com.nexordem.email.AgendaIcs.gerar(porSlug(slug), linkPagina);
    }

    @Transactional(readOnly = true)
    public EventoPublicoDTO pagina(String slug) {
        Evento e = porSlug(slug);
        LocalDateTime agora = LocalDateTime.now();
        Map<Long, Long> vendidos = calculadora.vendidosPorLote(e.getId());
        CalculadoraPreco.Lote atual = loteAtual(e, agora);
        List<EventoPublicoDTO.Lote> lotes = loteRepository.findByEventoIdOrderByOrdemAscInicioVigenciaAscIdAsc(e.getId())
                .stream()
                .map(l -> new EventoPublicoDTO.Lote(l.getNome(), l.getValor(), l.getInicioVigencia(),
                        l.getFimVigencia(), atual != null && l.getId().equals(atual.id()),
                        l.getQuantidadeMaxima() != null
                                && vendidos.getOrDefault(l.getId(), 0L) >= l.getQuantidadeMaxima()))
                .toList();
        List<RegraDesconto> regras = regraRepository.listarDoEvento(e.getId()).stream()
                .filter(r -> r.isAtivo() && vigente(r, agora)).toList();
        List<EventoPublicoDTO.Desconto> descontos = regras.stream()
                .filter(r -> r.getCriterio() != CriterioDesconto.CUPOM && r.getCriterio() != CriterioDesconto.LISTA_CPF)
                .filter(r -> r.getLimiteUsos() == null || r.getUsosRealizados() < r.getLimiteUsos())
                .map(r -> new EventoPublicoDTO.Desconto(r.getNome(), r.getTipo(), r.getValor(), quem(r),
                        r.isExigeComprovante()))
                .toList();
        Integer vagas = e.getCapacidade() == null ? null
                : (int) Math.max(0, e.getCapacidade() - inscricaoRepository.countByEventoIdAndStatusIn(e.getId(),
                        StatusInscricao.OCUPAM_VAGA));
        String situacao = situacao(e, agora);
        return new EventoPublicoDTO(e.getSlug(), e.getTitulo(), e.getDescricao(), e.getTipo(), e.getModalidade(),
                e.getStatus(), e.getMotivoCancelamento(), e.getDataInicio(), e.getDataFim(), e.getLocal(),
                e.getEndereco(), e.getCargaHorariaTotal(), e.getUnidade().getNome(),
                e.getComissao() == null ? null : e.getComissao().getNome(), ArquivoService.urlPublica(e.getBanner()),
                e.isGratuito(), e.getValorBase(), atual == null ? null : atual.nome(),
                e.isGratuito() ? null : atual != null ? atual.valor() : e.getValorBase(), lotes, descontos, vagas,
                e.isPermiteListaEspera(), e.getInscricoesAbertura(), e.getInscricoesEncerramento(), situacao == null,
                situacao,
                sessaoRepository.findByEventoIdOrderByOrdemAscInicioAscIdAsc(e.getId()).stream()
                        .map(s -> new EventoPublicoDTO.Sessao(s.getTitulo(), s.getDescricao(), s.getInicio(),
                                s.getFim(), s.getLocal(), s.getCargaHoraria()))
                        .toList(),
                equipeRepository.listarDoEvento(e.getId()).stream().filter(m -> m.isExibirNaPaginaPublica())
                        .map(m -> new EventoPublicoDTO.Membro(m.getPessoa().getNomeCompleto(), m.getFuncao(),
                                m.getFuncaoDescricao(), m.getMiniCurriculo(), ArquivoService.urlPublica(m.getFoto()),
                                m.getSessao() == null ? null : m.getSessao().getTitulo()))
                        .toList(),
                categorias.listar(empresaDaUnidade.id(e.getUnidade().getId()), true), perguntas.doEvento(e.getId()),
                regras.stream().anyMatch(r -> r.getCriterio() == CriterioDesconto.CUPOM), captcha.chaveSite(),
                e.getUnidade().getId());
    }

    @Transactional(readOnly = true)
    public ResultadoPrecoDTO simular(String slug, SimulacaoPublicaDTO dto) {
        Evento e = porSlug(slug);
        return calculadora.simularPublico(e, categorias.ativa(empresaDaUnidade.id(e.getUnidade().getId()), dto.categoriaId()), dto.cpf(), dto.cupom());
    }

    // ---------------------------- inscricao ----------------------------

    /** Formulario publico. Resposta igual a da consulta, para a tela de confirmacao. */
    @Transactional
    public MinhaInscricaoDTO inscrever(String slug, InscricaoPublicaEventoDTO dto, MultipartFile comprovante,
            String ip) {
        if (dto.site() != null && !dto.site().isBlank()) {
            throw new NegocioException("ENVIO_RECUSADO", "Não foi possível concluir a inscrição.");
        }
        captcha.verificar(dto.captcha(), ip);
        if (!Boolean.TRUE.equals(dto.aceiteLgpd())) {
            throw new NegocioException("CONSENTIMENTO_OBRIGATORIO",
                    "É preciso concordar com o uso dos dados para se inscrever.");
        }
        Evento e = eventoRepository.travar(porSlug(slug).getId()).orElseThrow();
        String situacao = situacao(e, LocalDateTime.now());
        if (situacao != null) {
            throw new NegocioException("INSCRICOES_FECHADAS", situacao);
        }
        CategoriaParticipante categoria = categorias.ativa(empresaDaUnidade.id(e.getUnidade().getId()),
                dto.categoriaId());
        String respostas = perguntas.validarRespostas(e.getId(), dto.respostas());
        Pessoa pessoa = participantes.localizarOuCriar(empresaDaUnidade.referencia(e.getUnidade().getId()), dto.participante(), categoria);
        Arquivo arquivo = comprovante == null || comprovante.isEmpty() ? null
                : arquivos.receber(comprovante, TipoUpload.IMAGEM_OU_PDF, false);
        InscricaoEvento i = inscricoes.inscrever(e, new InscricaoEventoService.Pedido(pessoa, categoria, dto.cupom(),
                respostas, arquivo, OrigemInscricao.FORMULARIO_PUBLICO, true, false));
        return minha(i);
    }

    // ---------------------------- minha inscricao ----------------------------

    @Transactional(readOnly = true)
    public MinhaInscricaoDTO consultar(ConsultaInscricaoDTO dto) {
        return minha(localizar(dto));
    }

    @Transactional
    public MinhaInscricaoDTO cancelar(ConsultaInscricaoDTO dto) {
        InscricaoEvento i = localizar(dto);
        eventoRepository.travar(i.getEvento().getId());
        if (!podeCancelar(i, LocalDateTime.now())) {
            throw new NegocioException("CANCELAMENTO_FORA_DO_PRAZO",
                    "O prazo para cancelar pela internet terminou. Fale com a organização do evento.");
        }
        inscricoes.encerrar(i, StatusInscricao.CANCELADA, "Cancelada pelo participante");
        return minha(i);
    }

    @Transactional
    public MinhaInscricaoDTO enviarComprovanteCategoria(ConsultaInscricaoDTO dto, MultipartFile arquivo) {
        InscricaoEvento i = localizar(dto);
        inscricoes.receberComprovante(i, arquivo);
        return minha(i);
    }

    @Transactional
    public MinhaInscricaoDTO enviarComprovantePagamento(ConsultaInscricaoDTO dto, MultipartFile arquivo) {
        InscricaoEvento i = localizar(dto);
        pagamentos.enviarPeloParticipante(i, arquivo);
        return minha(i);
    }

    // ------------------------------------------------------------------

    /** Inscricao pelo codigo + CPF (tambem usada para baixar certificados). */
    InscricaoEvento localizar(ConsultaInscricaoDTO dto) {
        InscricaoEvento i = buscar(dto);
        EmpresaDaAcaoPublica.marcar(empresaDaUnidade.id(i.getEvento().getUnidade().getId()));
        return i;
    }

    private InscricaoEvento buscar(ConsultaInscricaoDTO dto) {
        String cpf = CpfUtils.normalizar(dto.cpf());
        return inscricaoRepository.findByCodigo(dto.codigo().trim().toUpperCase())
                .filter(i -> cpf != null && cpf.equals(i.getPessoa().getCpf()))
                .orElseThrow(() -> new NegocioException("INSCRICAO_NAO_ENCONTRADA",
                        "Não encontramos inscrição com este código e CPF."));
    }

    private Evento porSlug(String slug) {
        Evento e = eventoRepository.findBySlug(slug).filter(x -> VISIVEIS.contains(x.getStatus()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Evento", slug));
        EmpresaDaAcaoPublica.marcar(empresaDaUnidade.id(e.getUnidade().getId()));
        return e;
    }

    /** Nulo quando as inscricoes publicas estao abertas; senao, o motivo. */
    static String situacao(Evento e, LocalDateTime agora) {
        return switch (e.getStatus()) {
            case CANCELADO -> "Este evento foi cancelado.";
            case FINALIZADO, EM_ANDAMENTO -> "As inscrições estão encerradas.";
            case INSCRICOES_ENCERRADAS -> "As inscrições estão encerradas.";
            case RASCUNHO -> "Este evento ainda não está publicado.";
            case PUBLICADO -> {
                if (e.getInscricoesAbertura() != null && agora.isBefore(e.getInscricoesAbertura())) {
                    yield "As inscrições ainda não abriram.";
                }
                if ((e.getInscricoesEncerramento() != null && agora.isAfter(e.getInscricoesEncerramento()))
                        || agora.isAfter(e.getDataFim())) {
                    yield "As inscrições estão encerradas.";
                }
                yield null;
            }
        };
    }

    private CalculadoraPreco.Lote loteAtual(Evento e, LocalDateTime agora) {
        if (e.isGratuito()) {
            return null;
        }
        Map<Long, Long> vendidos = calculadora.vendidosPorLote(e.getId());
        List<CalculadoraPreco.Lote> lotes = loteRepository.findByEventoIdOrderByOrdemAscInicioVigenciaAscIdAsc(e.getId())
                .stream().map((LoteIngresso l) -> new CalculadoraPreco.Lote(l.getId(), l.getNome(), l.getValor(),
                        l.getInicioVigencia(), l.getFimVigencia(), l.getQuantidadeMaxima(),
                        vendidos.getOrDefault(l.getId(), 0L).intValue(), l.getOrdem()))
                .toList();
        return CalculadoraPreco.loteVigente(lotes, agora).orElse(null);
    }

    private static boolean vigente(RegraDesconto r, LocalDateTime agora) {
        return (r.getInicioVigencia() == null || !agora.isBefore(r.getInicioVigencia()))
                && (r.getFimVigencia() == null || !agora.isAfter(r.getFimVigencia()));
    }

    private static String quem(RegraDesconto r) {
        return switch (r.getCriterio()) {
            case CATEGORIA -> r.getCategoria().getNome();
            case MEMBRO_COMISSAO -> r.getComissao() != null ? "Integrantes da " + r.getComissao().getNome()
                    : "Integrantes de comissões da " + r.getEvento().getUnidade().getNome();
            case PRIMEIROS_N -> "Primeiras " + r.getLimiteUsos() + " inscrições confirmadas";
            case CUPOM, LISTA_CPF -> null;
        };
    }

    private static boolean podeCancelar(InscricaoEvento i, LocalDateTime agora) {
        Evento e = i.getEvento();
        return i.getStatus().isAtiva() && !e.getStatus().isEncerrado()
                && agora.isBefore(e.getDataInicio().minusHours(e.getHorasLimiteCancelamento()));
    }

    MinhaInscricaoDTO minha(InscricaoEvento i) {
        Evento e = i.getEvento();
        LocalDateTime agora = LocalDateTime.now();
        Integer posicao = null;
        if (i.getStatus() == StatusInscricao.LISTA_ESPERA) {
            posicao = (int) inscricaoRepository.listarPorStatus(e.getId(), Set.of(StatusInscricao.LISTA_ESPERA))
                    .stream().filter(o -> o.getDataInscricao().isBefore(i.getDataInscricao())
                            || (o.getDataInscricao().isEqual(i.getDataInscricao()) && o.getId() < i.getId()))
                    .count() + 1;
        }
        var pgs = pagamentoRepository.findByInscricaoIdOrderByCriadoEmDescIdDesc(i.getId());
        boolean pendente = i.getStatus() == StatusInscricao.PENDENTE_PAGAMENTO;
        return new MinhaInscricaoDTO(i.getCodigo(), i.getPessoa().getNomeCompleto(),
                CpfUtils.mascarar(i.getPessoa().getCpf()), i.getCategoria().getNome(), i.getStatus(), e.getTitulo(),
                e.getSlug(), e.getDataInicio(), e.getDataFim(), e.getLocal(), i.getValorBase(), i.getValorDesconto(),
                i.getValorFinal(), i.isIsento(), inscricoes.descontos(i),
                pendente ? e.getInstrucoesPagamento() : null, i.isExigeComprovante(), i.getComprovanteStatus(),
                i.getComprovanteObservacao(),
                pgs.stream().map(p -> new MinhaInscricaoDTO.PagamentoParticipante(p.getValor(), p.getStatus(),
                        p.getCriadoEm())).toList(),
                podeCancelar(i, agora), e.getDataInicio().minusHours(e.getHorasLimiteCancelamento()),
                pendente && pgs.stream().noneMatch(p -> p.getStatus() == com.nexordem.enumerator.StatusPagamento.PENDENTE),
                posicao);
    }
}
