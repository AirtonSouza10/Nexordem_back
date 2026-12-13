package com.nexordem.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.hub.EmpresaDaUnidade;
import com.nexordem.dominio.EventosDominio;
import com.nexordem.dto.DadosParticipanteDTO;
import com.nexordem.dto.InscricaoEventoDTO;
import com.nexordem.dto.InscricaoEventoResumoDTO;
import com.nexordem.dto.InscricaoManualDTO;
import com.nexordem.dto.PagamentoDTO;
import com.nexordem.dto.ResultadoPrecoDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.CategoriaParticipante;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.LoteIngresso;
import com.nexordem.entidade.Pagamento;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.RegraDesconto;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.OrigemInscricao;
import com.nexordem.enumerator.StatusComprovante;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.enumerator.StatusPagamento;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.preco.CalculadoraPreco;
import com.nexordem.repository.EventoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.LoteIngressoRepository;
import com.nexordem.repository.PagamentoRepository;
import com.nexordem.repository.PessoaRepository;
import com.nexordem.repository.RegraDescontoRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.utils.CpfUtils;
import com.nexordem.utils.TextoUtils;

import jakarta.persistence.criteria.Join;
import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Inscricoes de evento.
 *
 * <h2>Situacao</h2>
 * Depois de entrar (fora da lista de espera), a situacao e sempre recalculada por {@link #reavaliar}:
 * <ol>
 * <li>valor final maior que zero e nenhum pagamento confirmado: PENDENTE_PAGAMENTO;</li>
 * <li>comprovante de categoria exigido e ainda nao aprovado: PENDENTE_APROVACAO;</li>
 * <li>senao: CONFIRMADA.</li>
 * </ol>
 * <h2>Concorrencia</h2>
 * Toda operacao que ocupa ou libera vaga, ou consome uso de regra, trava a linha do evento
 * ({@code SELECT ... FOR UPDATE}). Assim capacidade, quantidade dos lotes, "primeiros N" e limite de cupons nao
 * estouram com inscricoes simultaneas.
 * <h2>Uso das regras</h2>
 * O uso (cupom, primeiros N, limite) e contado quando a inscricao vira CONFIRMADA e devolvido quando ela deixa de
 * ser confirmada (cancelamento, estorno). A inscricao mantem o preco calculado na hora em que foi feita.
 */
@Service
@RequiredArgsConstructor
public class InscricaoEventoService {

    static final String ENTIDADE = "InscricaoEvento";
    private static final String ALFABETO = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final InscricaoEventoRepository repository;
    private final EmpresaDaUnidade empresaDaUnidade;
    private final EventoRepository eventoRepository;
    private final PagamentoRepository pagamentoRepository;
    private final RegraDescontoRepository regraRepository;
    private final LoteIngressoRepository loteRepository;
    private final PessoaRepository pessoaRepository;
    private final UsuarioRepository usuarioRepository;
    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final EscopoUnidadeService escopo;
    private final CalculadoraPrecoService calculadora;
    private final CategoriaParticipanteService categorias;
    private final ParticipanteEventoService participantes;
    private final PerguntaFormularioService perguntas;
    private final ArquivoService arquivos;
    private final AuditoriaService auditoria;
    private final ApplicationEventPublisher eventos;
    private final ObjectMapper json;

    // ---------------------------- criacao ----------------------------

    /** Dados comuns a todas as formas de inscricao. */
    public record Pedido(Pessoa pessoa, CategoriaParticipante categoria, String cupom, String respostasJson,
            Arquivo comprovante, OrigemInscricao origem, boolean aceiteLgpd, boolean comprovanteAprovado) {
    }

    /**
     * Cria a inscricao num evento ja travado pela transacao. Quem chama confere permissoes e se o evento aceita
     * inscricoes por aquela via.
     */
    @Transactional
    public InscricaoEvento inscrever(Evento evento, Pedido p) {
        InscricaoEvento i = repository.findByEventoIdAndPessoaId(evento.getId(), p.pessoa().getId()).orElse(null);
        if (i != null && i.getStatus().isAtiva()) {
            throw new NegocioException("JA_INSCRITO", p.origem() == OrigemInscricao.FORMULARIO_PUBLICO
                    ? "Já existe uma inscrição com este CPF neste evento. Consulte em \"Minha inscrição\"."
                    : p.pessoa().getNomeCompleto() + " já está inscrito(a) neste evento (" + i.getCodigo() + ").");
        }
        boolean reaproveitada = i != null;
        if (i == null) {
            i = new InscricaoEvento();
            i.setEvento(evento);
            i.setPessoa(p.pessoa());
            i.setCodigo(novoCodigo());
        }

        CalculadoraPreco.Resultado preco = calculadora.calcular(evento, p.pessoa(), p.pessoa().getCpf(),
                p.categoria(), p.cupom(), LocalDateTime.now());
        if (preco.cupomInvalido()) {
            throw new NegocioException("CUPOM_INVALIDO",
                    "O cupom informado não existe, não vale para esta inscrição ou já se esgotou.");
        }

        i.setCategoria(p.categoria());
        i.setLote(preco.loteId() == null ? null : loteRepository.getReferenceById(preco.loteId()));
        i.setOrigem(p.origem());
        i.setValorBase(preco.valorBase());
        i.setValorDesconto(preco.valorDesconto());
        i.setValorFinal(preco.valorFinal());
        i.setIsento(preco.isento());
        i.setRegrasAplicadas(preco.descontos().isEmpty() ? null
                : json.writeValueAsString(CalculadoraPrecoService.toDTO(preco).descontos()));
        i.setUsosConsumidos(false);
        i.setCupomInformado(CalculadoraPreco.normalizarCupom(p.cupom()));
        i.setExigeComprovante(preco.exigeComprovante());
        i.setComprovante(preco.exigeComprovante() ? p.comprovante() : null);
        i.setComprovanteStatus(!preco.exigeComprovante() ? null
                : p.comprovanteAprovado() ? StatusComprovante.APROVADO
                : p.comprovante() != null ? StatusComprovante.PENDENTE : null);
        i.setComprovanteObservacao(null);
        i.setRespostasFormulario(p.respostasJson());
        i.setAceiteLgpd(p.aceiteLgpd());
        i.setDataAceite(p.aceiteLgpd() ? LocalDateTime.now() : null);
        i.setDataInscricao(LocalDateTime.now());
        i.setConfirmadaEm(null);
        i.setCanceladaEm(null);
        i.setMotivoCancelamento(null);
        i.setCriadoPor(p.origem() == OrigemInscricao.FORMULARIO_PUBLICO ? null : usuarioIdOuNulo());

        boolean lotado = evento.getCapacidade() != null
                && repository.countByEventoIdAndStatusIn(evento.getId(), StatusInscricao.OCUPAM_VAGA)
                        >= evento.getCapacidade();
        if (lotado && !evento.isPermiteListaEspera()) {
            throw new NegocioException("VAGAS_ESGOTADAS", "As vagas deste evento estão esgotadas.");
        }
        i.setStatus(lotado ? StatusInscricao.LISTA_ESPERA : StatusInscricao.PENDENTE_PAGAMENTO);
        repository.saveAndFlush(i);
        if (!lotado) {
            reavaliar(i);
        }
        auditoria.registrar(ENTIDADE, i.getId(), reaproveitada ? AcaoAuditoria.EDICAO : AcaoAuditoria.CRIACAO, null,
                toResumo(i));
        eventos.publishEvent(new EventosDominio.InscricaoRecebida(i.getId()));
        return i;
    }

    /** Inscricao feita pela equipe do evento. */
    @Transactional
    public InscricaoEventoDTO criarManual(Long eventoId, InscricaoManualDTO dto) {
        Evento evento = travarParaEquipe(eventoId);
        CategoriaParticipante categoria = categorias.ativa(empresaDaUnidade.id(evento.getUnidade().getId()),
                dto.categoriaId());
        Pessoa pessoa = pessoaDoPedido(evento, dto.pessoaId(), dto.participante(), categoria);
        String respostas = perguntas.validarRespostas(eventoId, dto.respostas());
        InscricaoEvento i = inscrever(evento, new Pedido(pessoa, categoria, dto.cupom(), respostas, null,
                OrigemInscricao.MANUAL, false, Boolean.TRUE.equals(dto.comprovanteAprovado())));
        return toDetalhe(i);
    }

    /** Pessoa ja cadastrada (por id) ou dados de uma nova. */
    Pessoa pessoaDoPedido(Evento evento, Long pessoaId, DadosParticipanteDTO dados, CategoriaParticipante categoria) {
        var empresa = empresaDaUnidade.referencia(evento.getUnidade().getId());
        if (pessoaId != null) {
            // so pessoas da empresa do evento
            return pessoaRepository.findByIdAndEmpresaId(pessoaId, empresa.getId())
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Pessoa", pessoaId));
        }
        if (dados == null) {
            throw new NegocioException("PARTICIPANTE_OBRIGATORIO", "Escolha a pessoa ou informe os dados dela.");
        }
        return participantes.localizarOuCriar(empresa, dados, categoria);
    }

    // ---------------------------- situacao ----------------------------

    /** Recalcula a situacao de uma inscricao que ocupa vaga e trata as transicoes (uso das regras, eventos). */
    void reavaliar(InscricaoEvento i) {
        StatusInscricao antes = i.getStatus();
        if (!StatusInscricao.OCUPAM_VAGA.contains(antes)) {
            return;
        }
        boolean pago = i.getValorFinal().signum() == 0
                || pagamentoRepository.findByInscricaoIdOrderByCriadoEmDescIdDesc(i.getId()).stream()
                        .anyMatch(pg -> pg.getStatus() == StatusPagamento.CONFIRMADO);
        StatusInscricao novo = !pago ? StatusInscricao.PENDENTE_PAGAMENTO
                : i.isExigeComprovante() && i.getComprovanteStatus() != StatusComprovante.APROVADO
                        ? StatusInscricao.PENDENTE_APROVACAO
                        : StatusInscricao.CONFIRMADA;
        i.setStatus(novo);
        if (novo == StatusInscricao.CONFIRMADA && !i.isUsosConsumidos()) {
            alterarUsos(i, +1);
            i.setConfirmadaEm(LocalDateTime.now());
            eventos.publishEvent(new EventosDominio.InscricaoConfirmada(i.getId()));
        } else if (novo != StatusInscricao.CONFIRMADA && i.isUsosConsumidos()) {
            alterarUsos(i, -1);
            i.setConfirmadaEm(null);
        }
        repository.saveAndFlush(i);
    }

    /** Conta (+1) ou devolve (-1) o uso das regras aplicadas. Nunca passa do limite nem fica negativo. */
    private void alterarUsos(InscricaoEvento i, int delta) {
        for (ResultadoPrecoDTO.Desconto d : descontos(i)) {
            if (d.regraId() == null) {
                continue;
            }
            RegraDesconto r = regraRepository.findById(d.regraId()).orElse(null);
            if (r == null) {
                continue;
            }
            int usos = r.getUsosRealizados() + delta;
            if (usos < 0 || (r.getLimiteUsos() != null && usos > r.getLimiteUsos())) {
                continue;
            }
            r.setUsosRealizados(usos);
            regraRepository.save(r);
        }
        i.setUsosConsumidos(delta > 0);
    }

    /** Cancela ou recusa, devolve o uso das regras e chama o primeiro da lista de espera. */
    void encerrar(InscricaoEvento i, StatusInscricao destino, String motivo) {
        if (!i.getStatus().isAtiva()) {
            throw new NegocioException("INSCRICAO_ENCERRADA", "Esta inscrição já está cancelada ou recusada.");
        }
        boolean ocupavaVaga = StatusInscricao.OCUPAM_VAGA.contains(i.getStatus());
        if (i.isUsosConsumidos()) {
            alterarUsos(i, -1);
        }
        i.setStatus(destino);
        i.setCanceladaEm(LocalDateTime.now());
        i.setMotivoCancelamento(motivo == null || motivo.isBlank() ? null : motivo.trim());
        repository.saveAndFlush(i);
        for (Pagamento pg : pagamentoRepository.findByInscricaoIdOrderByCriadoEmDescIdDesc(i.getId())) {
            if (pg.getStatus() == StatusPagamento.PENDENTE) {
                pg.setStatus(StatusPagamento.CANCELADO);
                pagamentoRepository.save(pg);
            }
        }
        eventos.publishEvent(new EventosDominio.InscricaoCancelada(i.getId()));
        if (ocupavaVaga) {
            promoverListaEspera(i.getEvento());
        }
    }

    /** Enquanto houver vaga, tira o primeiro da lista de espera (ordem de chegada). */
    void promoverListaEspera(Evento evento) {
        if (evento.getStatus().isEncerrado()) {
            return;
        }
        while (evento.getCapacidade() == null
                || repository.countByEventoIdAndStatusIn(evento.getId(), StatusInscricao.OCUPAM_VAGA)
                        < evento.getCapacidade()) {
            InscricaoEvento proximo = repository
                    .findFirstByEventoIdAndStatusOrderByDataInscricaoAscIdAsc(evento.getId(),
                            StatusInscricao.LISTA_ESPERA)
                    .orElse(null);
            if (proximo == null) {
                return;
            }
            promover(proximo);
        }
    }

    private void promover(InscricaoEvento i) {
        i.setStatus(StatusInscricao.PENDENTE_PAGAMENTO);
        repository.saveAndFlush(i);
        reavaliar(i);
        eventos.publishEvent(new EventosDominio.InscricaoPromovida(i.getId()));
    }

    // ---------------------------- acoes da equipe ----------------------------

    @Transactional
    public InscricaoEventoDTO cancelar(Long eventoId, Long id, String motivo) {
        travarParaEquipe(eventoId);
        InscricaoEvento i = carregar(eventoId, id);
        InscricaoEventoResumoDTO antes = toResumo(i);
        encerrar(i, StatusInscricao.CANCELADA, motivo);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.INATIVACAO, antes, toResumo(i));
        return toDetalhe(i);
    }

    @Transactional
    public InscricaoEventoDTO recusar(Long eventoId, Long id, String motivo) {
        travarParaEquipe(eventoId);
        InscricaoEvento i = carregar(eventoId, id);
        InscricaoEventoResumoDTO antes = toResumo(i);
        encerrar(i, StatusInscricao.RECUSADA, motivo);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.REJEICAO, antes, toResumo(i));
        return toDetalhe(i);
    }

    /** Tira da lista de espera mesmo sem vaga (decisao da equipe, por exemplo depois de aumentar a sala). */
    @Transactional
    public InscricaoEventoDTO promoverManual(Long eventoId, Long id) {
        travarParaEquipe(eventoId);
        InscricaoEvento i = carregar(eventoId, id);
        if (i.getStatus() != StatusInscricao.LISTA_ESPERA) {
            throw new NegocioException("NAO_ESTA_NA_LISTA", "Esta inscrição não está na lista de espera.");
        }
        InscricaoEventoResumoDTO antes = toResumo(i);
        promover(i);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, toResumo(i));
        return toDetalhe(i);
    }

    @Transactional
    public InscricaoEventoDTO avaliarComprovante(Long eventoId, Long id, boolean aprovar, String observacao) {
        travarParaEquipe(eventoId);
        InscricaoEvento i = carregar(eventoId, id);
        if (!i.isExigeComprovante() || !i.getStatus().isAtiva()) {
            throw new NegocioException("SEM_COMPROVANTE", "Esta inscrição não tem comprovante para avaliar.");
        }
        if (!aprovar && (observacao == null || observacao.isBlank())) {
            throw new NegocioException("MOTIVO_OBRIGATORIO", "Diga ao participante por que o comprovante foi recusado.");
        }
        InscricaoEventoResumoDTO antes = toResumo(i);
        i.setComprovanteStatus(aprovar ? StatusComprovante.APROVADO : StatusComprovante.RECUSADO);
        i.setComprovanteObservacao(aprovar ? null : observacao.trim());
        repository.saveAndFlush(i);
        reavaliar(i);
        auditoria.registrar(ENTIDADE, id, aprovar ? AcaoAuditoria.APROVACAO : AcaoAuditoria.REJEICAO, antes,
                toResumo(i));
        return toDetalhe(i);
    }

    /** Comprovante de categoria anexado pela equipe (ex.: recebido por e-mail). */
    @Transactional
    public InscricaoEventoDTO anexarComprovante(Long eventoId, Long id, MultipartFile arquivo) {
        travarParaEquipe(eventoId);
        InscricaoEvento i = carregar(eventoId, id);
        receberComprovante(i, arquivo);
        return toDetalhe(i);
    }

    void receberComprovante(InscricaoEvento i, MultipartFile arquivo) {
        if (!i.isExigeComprovante() || !i.getStatus().isAtiva()) {
            throw new NegocioException("SEM_COMPROVANTE", "Esta inscrição não precisa de comprovante de categoria.");
        }
        if (i.getComprovanteStatus() == StatusComprovante.APROVADO) {
            throw new NegocioException("COMPROVANTE_APROVADO", "O comprovante já foi aprovado.");
        }
        i.setComprovante(arquivos.receber(arquivo, TipoUpload.IMAGEM_OU_PDF, false));
        i.setComprovanteStatus(StatusComprovante.PENDENTE);
        i.setComprovanteObservacao(null);
        repository.saveAndFlush(i);
        auditoria.registrar(ENTIDADE, i.getId(), AcaoAuditoria.EDICAO, null, toResumo(i));
    }

    @Transactional(readOnly = true)
    public Arquivo comprovante(Long eventoId, Long id) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        InscricaoEvento i = carregar(eventoId, id);
        if (i.getComprovante() == null) {
            throw new RecursoNaoEncontradoException("Comprovante", id);
        }
        return (Arquivo) org.hibernate.Hibernate.unproxy(i.getComprovante());
    }

    /** Evento cancelado: cancela as inscricoes ativas (o e-mail de cancelamento e disparado pela fase 4). */
    @EventListener
    public void aoCancelarEvento(EventosDominio.EventoCancelado e) {
        for (InscricaoEvento i : repository.listarPorStatus(e.eventoId(), Set.of(StatusInscricao.PENDENTE_PAGAMENTO,
                StatusInscricao.PENDENTE_APROVACAO, StatusInscricao.CONFIRMADA, StatusInscricao.LISTA_ESPERA))) {
            if (i.isUsosConsumidos()) {
                alterarUsos(i, -1);
            }
            i.setStatus(StatusInscricao.CANCELADA);
            i.setCanceladaEm(LocalDateTime.now());
            i.setMotivoCancelamento("Evento cancelado: " + e.motivo());
            repository.save(i);
            eventos.publishEvent(new EventosDominio.InscricaoCancelada(i.getId()));
        }
        repository.flush();
    }

    // ---------------------------- consultas ----------------------------

    public record Filtro(StatusInscricao status, Long categoriaId, String termo) {
    }

    @Transactional(readOnly = true)
    public Page<InscricaoEventoResumoDTO> listar(Long eventoId, Filtro f, Pageable pageable) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        return repository.findAll(especificacao(eventoId, f), pageable).map(this::toResumo);
    }

    public Specification<InscricaoEvento> especificacao(Long eventoId, Filtro f) {
        Specification<InscricaoEvento> spec = (root, q, cb) -> cb.equal(root.get("evento").get("id"), eventoId);
        if (f.status() != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("status"), f.status()));
        }
        if (f.categoriaId() != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("categoria").get("id"), f.categoriaId()));
        }
        if (f.termo() != null && !f.termo().isBlank()) {
            String termo = f.termo().trim();
            String digitos = TextoUtils.digitosDeDocumento(termo);
            String nome = "%" + termo.toLowerCase() + "%";
            spec = spec.and((root, q, cb) -> {
                Join<InscricaoEvento, Pessoa> p = root.join("pessoa");
                var ou = cb.or(
                        cb.like(cb.lower(p.get("nomeCompleto")), nome),
                        cb.like(cb.lower(p.get("email")), "%" + termo.toLowerCase() + "%"),
                        cb.equal(cb.upper(root.get("codigo")), termo.toUpperCase()));
                return digitos.length() >= 3 ? cb.or(ou, cb.like(p.get("cpf"), "%" + digitos + "%")) : ou;
            });
        }
        return spec;
    }

    /** Contagem por situacao, para o topo da tela de inscricoes. */
    @Transactional(readOnly = true)
    public Map<String, Long> resumo(Long eventoId) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        Map<String, Long> mapa = new HashMap<>();
        for (StatusInscricao s : StatusInscricao.values()) {
            mapa.put(s.name(), 0L);
        }
        for (Object[] linha : repository.contarPorStatus(eventoId)) {
            mapa.put(((StatusInscricao) linha[0]).name(), (Long) linha[1]);
        }
        return mapa;
    }

    @Transactional(readOnly = true)
    public InscricaoEventoDTO buscar(Long eventoId, Long id) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        return toDetalhe(carregar(eventoId, id));
    }

    // ------------------------------------------------------------------

    /** Trava o evento e confere se a equipe pode mexer nas inscricoes. */
    Evento travarParaEquipe(Long eventoId) {
        Evento evento = eventoRepository.travar(eventoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Evento", eventoId));
        acesso.exigirOrganizacao(evento);
        if (evento.getStatus().isEncerrado()) {
            throw new NegocioException("EVENTO_ENCERRADO",
                    "As inscrições de eventos finalizados ou cancelados não podem ser alteradas.");
        }
        return evento;
    }

    InscricaoEvento carregar(Long eventoId, Long id) {
        return repository.findById(id).filter(i -> i.getEvento().getId().equals(eventoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Inscrição", id));
    }

    private String novoCodigo() {
        String codigo;
        do {
            StringBuilder sb = new StringBuilder("EVT-");
            for (int k = 0; k < 6; k++) {
                sb.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
            }
            codigo = sb.toString();
        } while (repository.existsByCodigo(codigo));
        return codigo;
    }

    private Long usuarioIdOuNulo() {
        try {
            return escopo.usuarioLogado().getId();
        } catch (RuntimeException e) {
            return null;
        }
    }

    List<ResultadoPrecoDTO.Desconto> descontos(InscricaoEvento i) {
        return i.getRegrasAplicadas() == null ? List.of()
                : json.readValue(i.getRegrasAplicadas(), new TypeReference<List<ResultadoPrecoDTO.Desconto>>() {
                });
    }

    public InscricaoEventoResumoDTO toResumo(InscricaoEvento i) {
        Pessoa p = i.getPessoa();
        return new InscricaoEventoResumoDTO(i.getId(), i.getCodigo(), p.getId(), p.getNomeCompleto(),
                CpfUtils.mascarar(p.getCpf()), p.getEmail(), i.getCategoria().getNome(), i.getStatus(),
                i.getOrigem(), i.getValorFinal(), i.isIsento(), i.isExigeComprovante(), i.getComprovanteStatus(),
                i.getDataInscricao());
    }

    public InscricaoEventoDTO toDetalhe(InscricaoEvento i) {
        Pessoa p = i.getPessoa();
        LoteIngresso lote = i.getLote();
        List<PagamentoDTO> pagamentos = new ArrayList<>();
        for (Pagamento pg : pagamentoRepository.findByInscricaoIdOrderByCriadoEmDescIdDesc(i.getId())) {
            pagamentos.add(toDTO(pg));
        }
        return new InscricaoEventoDTO(i.getId(), i.getEvento().getId(), i.getCodigo(), p.getId(), p.getNomeCompleto(),
                CpfUtils.formatar(p.getCpf()), p.getOabNumero() == null ? null : p.getOabNumero() + "/" + p.getOabUf(),
                p.getEmail(), p.getTelefone(), i.getCategoria().getId(), i.getCategoria().getNome(),
                lote == null ? null : lote.getNome(), i.getStatus(), i.getOrigem(), i.getValorBase(),
                i.getValorDesconto(), i.getValorFinal(), i.isIsento(), descontos(i), i.getCupomInformado(),
                i.isExigeComprovante(), i.getComprovante() != null, i.getComprovanteStatus(),
                i.getComprovanteObservacao(), perguntas.respostasLegiveis(i.getEvento().getId(),
                        i.getRespostasFormulario()),
                i.isAceiteLgpd(), i.getDataAceite(), i.getDataInscricao(), i.getConfirmadaEm(), i.getCanceladaEm(),
                i.getMotivoCancelamento(), pagamentos);
    }

    PagamentoDTO toDTO(Pagamento pg) {
        String quem = pg.getConfirmadoPor() == null ? null
                : usuarioRepository.findById(pg.getConfirmadoPor()).map(u -> u.getNome()).orElse(null);
        return new PagamentoDTO(pg.getId(), pg.getValor(), pg.getForma(), pg.getStatus(), pg.getComprovante() != null,
                pg.isEnviadoPeloParticipante(), quem, pg.getConfirmadoEm(), pg.getObservacao(), pg.getCriadoEm());
    }

    /** Situacoes do evento em que a equipe ainda inscreve. */
    static boolean aceitaInscricaoDaEquipe(Evento e) {
        return e.getStatus() != StatusEvento.CANCELADO && e.getStatus() != StatusEvento.FINALIZADO;
    }
}
