package com.nexordem.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.CheckinRequestDTO;
import com.nexordem.dto.PainelCheckinDTO;
import com.nexordem.dto.ParticipantePresencaDTO;
import com.nexordem.dto.PresencaLoteDTO;
import com.nexordem.dto.ResultadoCheckinDTO;
import com.nexordem.dto.ResultadoLoteDTO;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.Presenca;
import com.nexordem.entidade.SessaoEvento;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.MetodoPresenca;
import com.nexordem.enumerator.PapelEvento;
import com.nexordem.enumerator.SituacaoCheckin;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.presenca.CalculoFrequencia;
import com.nexordem.presenca.ListaPresencaPdf;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.PresencaRepository;
import com.nexordem.repository.SessaoEventoRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.utils.CpfUtils;

import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;

/**
 * Presenca (check-in) nas sessoes do evento.
 * <ul>
 * <li>So inscricoes CONFIRMADAS recebem presenca. As demais aparecem na busca, com o motivo.</li>
 * <li>Evento com programacao: presenca por sessao. Sem programacao: presenca no evento todo (sessao nula).</li>
 * <li>Check-in repetido nao e erro: devolve JA_REGISTRADA com o horario do primeiro.</li>
 * <li>Equipe de check-in registra e desfaz o que ela mesma registrou; a organizacao faz o lote e a lista em PDF.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class PresencaService {

    public enum FiltroPresenca {
        TODOS, PRESENTES, AUSENTES
    }

    /** Situacoes que aparecem na busca do check-in (para mostrar por que nao pode entrar). */
    private static final Set<StatusInscricao> NA_BUSCA = EnumSet.of(StatusInscricao.CONFIRMADA,
            StatusInscricao.PENDENTE_PAGAMENTO, StatusInscricao.PENDENTE_APROVACAO, StatusInscricao.LISTA_ESPERA);
    private static final Pattern CODIGO = Pattern.compile("(?<![A-Z0-9])EVT-[A-Z0-9]{4,8}(?![A-Z0-9])");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");

    private final PresencaRepository repository;
    private final InscricaoEventoRepository inscricoes;
    private final SessaoEventoRepository sessoes;
    private final EventoService eventoService;
    private final InscricaoEventoService inscricaoService;
    private final EventoAcessoService acesso;
    private final EscopoUnidadeService escopo;
    private final ListaPresencaPdf listaPdf;

    @Transactional(readOnly = true)
    public PainelCheckinDTO painel(Long eventoId) {
        Evento e = eventoService.carregar(eventoId);
        PapelEvento papel = acesso.exigirCheckin(e);
        List<SessaoEvento> todas = sessoes.findByEventoIdOrderByOrdemAscInicioAscIdAsc(eventoId);
        Map<Long, Long> presentes = new HashMap<>();
        for (Object[] linha : repository.contarPorSessao(eventoId)) {
            presentes.put((Long) linha[0], (Long) linha[1]);
        }
        long confirmadas = inscricoes.countByEventoIdAndStatusIn(eventoId, Set.of(StatusInscricao.CONFIRMADA));
        List<PainelCheckinDTO.Sessao> lista = todas.stream()
                .map(s -> new PainelCheckinDTO.Sessao(s.getId(), s.getTitulo(), s.getInicio(), s.getFim(),
                        s.getLocal(), s.getCargaHoraria(), presentes.getOrDefault(s.getId(), 0L)))
                .toList();
        return new PainelCheckinDTO(e.getId(), e.getTitulo(), e.getStatus(), papel, aceitaCheckin(e), confirmadas,
                presentes.getOrDefault(null, 0L), lista, sugerida(todas, LocalDateTime.now()),
                e.getFrequenciaMinimaCertificado());
    }

    /** A sessao acontecendo agora; senao a proxima de hoje; senao nenhuma (a tela usa a primeira). */
    static Long sugerida(List<SessaoEvento> todas, LocalDateTime agora) {
        LocalDate hoje = agora.toLocalDate();
        return todas.stream().filter(s -> !s.getInicio().isAfter(agora.plusMinutes(30)) && !s.getFim().isBefore(agora))
                .findFirst()
                .or(() -> todas.stream()
                        .filter(s -> s.getInicio().toLocalDate().equals(hoje) && s.getInicio().isAfter(agora))
                        .findFirst())
                .map(SessaoEvento::getId).orElse(null);
    }

    @Transactional
    public ResultadoCheckinDTO checkin(Long eventoId, CheckinRequestDTO dto) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirCheckin(e);
        exigirAberto(e);
        List<SessaoEvento> todas = sessoes.findByEventoIdOrderByOrdemAscInicioAscIdAsc(eventoId);
        SessaoEvento sessao = sessao(todas, dto.sessaoId());

        InscricaoEvento i = localizar(e, dto);
        if (i == null) {
            return new ResultadoCheckinDTO(SituacaoCheckin.NAO_ENCONTRADA, "Inscrição não encontrada neste evento.",
                    null);
        }
        Long sessaoId = sessao == null ? null : sessao.getId();
        if (i.getStatus() != StatusInscricao.CONFIRMADA) {
            return new ResultadoCheckinDTO(SituacaoCheckin.NAO_CONFIRMADA, motivo(i.getStatus()),
                    toDTO(i, List.of(), sessaoId, cargas(todas)));
        }
        Presenca existente = repository.daSessao(i.getId(), sessaoId).orElse(null);
        SituacaoCheckin situacao;
        String mensagem;
        if (existente != null) {
            situacao = SituacaoCheckin.JA_REGISTRADA;
            mensagem = "Check-in já feito " + (existente.getDataHora().toLocalDate().equals(LocalDate.now())
                    ? "às " + existente.getDataHora().format(HORA)
                    : "em " + existente.getDataHora().format(DATA_HORA)) + ".";
        } else {
            MetodoPresenca metodo = dto.metodo() == MetodoPresenca.QRCODE ? MetodoPresenca.QRCODE
                    : MetodoPresenca.MANUAL;
            registrar(i, sessao, metodo);
            situacao = SituacaoCheckin.REGISTRADA;
            mensagem = "Presença registrada.";
        }
        return new ResultadoCheckinDTO(situacao, mensagem,
                toDTO(i, repository.dasInscricoes(List.of(i.getId())), sessaoId, cargas(todas)));
    }

    @Transactional(readOnly = true)
    public Page<ParticipantePresencaDTO> listar(Long eventoId, Long sessaoId, String termo, FiltroPresenca filtro,
            int pagina, int tamanho) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirCheckin(e);
        List<SessaoEvento> todas = sessoes.findByEventoIdOrderByOrdemAscInicioAscIdAsc(eventoId);
        SessaoEvento sessao = sessao(todas, sessaoId);
        Long idSessao = sessao == null ? null : sessao.getId();

        boolean busca = termo != null && !termo.isBlank();
        Set<StatusInscricao> situacoes = busca ? NA_BUSCA : EnumSet.of(StatusInscricao.CONFIRMADA);
        Specification<InscricaoEvento> spec = inscricaoService
                .especificacao(eventoId, new InscricaoEventoService.Filtro(null, null, termo))
                .and((root, q, cb) -> root.get("status").in(situacoes));
        if (filtro == FiltroPresenca.PRESENTES || filtro == FiltroPresenca.AUSENTES) {
            boolean presentes = filtro == FiltroPresenca.PRESENTES;
            spec = spec.and((root, q, cb) -> {
                Subquery<Long> sub = q.subquery(Long.class);
                Root<Presenca> p = sub.from(Presenca.class);
                sub.select(p.get("id")).where(cb.equal(p.get("inscricao"), root),
                        idSessao == null ? cb.isNull(p.get("sessao")) : cb.equal(p.get("sessao").get("id"), idSessao));
                return presentes ? cb.exists(sub) : cb.not(cb.exists(sub));
            });
        }
        Page<InscricaoEvento> page = inscricoes.findAll(spec, PageRequest.of(Math.max(pagina, 0),
                Math.clamp(tamanho, 1, 100), Sort.by("pessoa.nomeCompleto").and(Sort.by("id"))));
        Map<Long, List<Presenca>> presencas = agrupar(
                page.getContent().stream().map(InscricaoEvento::getId).toList());
        Map<Long, Integer> cargas = cargas(todas);
        return page.map(i -> toDTO(i, presencas.getOrDefault(i.getId(), List.of()), idSessao, cargas));
    }

    @Transactional
    public void desfazer(Long eventoId, Long presencaId) {
        Evento e = eventoService.carregar(eventoId);
        PapelEvento papel = acesso.exigirCheckin(e);
        exigirAberto(e);
        Presenca p = repository.doEvento(presencaId, eventoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Presença", presencaId));
        if (papel == PapelEvento.CHECKIN) {
            Usuario u = escopo.usuarioLogado();
            if (p.getRegistradoPor() == null || !p.getRegistradoPor().getId().equals(u.getId())) {
                throw new AcessoNegadoException("A equipe de check-in só desfaz as presenças que ela registrou.");
            }
        }
        repository.delete(p);
    }

    /** Marca ou desmarca varias presencas de uma vez (lista assinada). Cada inscricao e tratada sozinha. */
    @Transactional
    public ResultadoLoteDTO lote(Long eventoId, PresencaLoteDTO dto) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        exigirAberto(e);
        SessaoEvento sessao = sessao(sessoes.findByEventoIdOrderByOrdemAscInicioAscIdAsc(eventoId), dto.sessaoId());
        Long sessaoId = sessao == null ? null : sessao.getId();
        List<Long> processados = new ArrayList<>();
        List<ResultadoLoteDTO.Falha> falhas = new ArrayList<>();
        for (Long id : dto.inscricaoIds().stream().filter(Objects::nonNull).distinct().toList()) {
            InscricaoEvento i = inscricoes.findById(id).filter(x -> x.getEvento().getId().equals(eventoId))
                    .orElse(null);
            if (i == null) {
                falhas.add(new ResultadoLoteDTO.Falha(id, null, "Inscrição não encontrada neste evento."));
                continue;
            }
            var existente = repository.daSessao(id, sessaoId);
            if (dto.presente()) {
                if (i.getStatus() != StatusInscricao.CONFIRMADA) {
                    falhas.add(new ResultadoLoteDTO.Falha(id, i.getCodigo(), motivo(i.getStatus())));
                    continue;
                }
                if (existente.isEmpty()) {
                    registrar(i, sessao, MetodoPresenca.LISTA);
                }
            } else {
                existente.ifPresent(repository::delete);
            }
            processados.add(id);
        }
        return new ResultadoLoteDTO(processados, falhas);
    }

    /** Lista de presenca em PDF para assinatura: inscricoes confirmadas, em ordem alfabetica. */
    @Transactional(readOnly = true)
    public ListaPresencaPdf.Arquivo listaPdf(Long eventoId, Long sessaoId) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        SessaoEvento sessao = sessao(sessoes.findByEventoIdOrderByOrdemAscInicioAscIdAsc(eventoId), sessaoId);
        List<InscricaoEvento> confirmadas = inscricoes.listarPorStatus(eventoId, Set.of(StatusInscricao.CONFIRMADA));
        return listaPdf.gerar(e, sessao, confirmadas);
    }

    /** Frequencia (0 a 100) de cada inscricao no evento, para as proximas etapas (certificados). */
    @Transactional(readOnly = true)
    public Map<Long, Integer> frequencias(Long eventoId, Collection<Long> inscricaoIds) {
        Map<Long, Integer> cargas = cargas(sessoes.findByEventoIdOrderByOrdemAscInicioAscIdAsc(eventoId));
        Map<Long, List<Presenca>> presencas = agrupar(inscricaoIds);
        Map<Long, Integer> r = new LinkedHashMap<>();
        for (Long id : inscricaoIds) {
            r.put(id, CalculoFrequencia.percentual(cargas, sessoesPresentes(presencas.getOrDefault(id, List.of()))));
        }
        return r;
    }

    // ------------------------------------------------------------------

    private void registrar(InscricaoEvento i, SessaoEvento sessao, MetodoPresenca metodo) {
        Presenca p = new Presenca();
        p.setInscricao(i);
        p.setSessao(sessao);
        p.setDataHora(LocalDateTime.now());
        p.setMetodo(metodo);
        p.setRegistradoPor(escopo.usuarioLogado());
        repository.saveAndFlush(p);
    }

    private static boolean aceitaCheckin(Evento e) {
        return e.getStatus() != StatusEvento.RASCUNHO && e.getStatus() != StatusEvento.CANCELADO;
    }

    private static void exigirAberto(Evento e) {
        if (!aceitaCheckin(e)) {
            throw new NegocioException("CHECKIN_INDISPONIVEL", e.getStatus() == StatusEvento.CANCELADO
                    ? "Evento cancelado: não há check-in."
                    : "Publique o evento antes de registrar presenças.");
        }
    }

    /** Valida a sessao escolhida: obrigatoria se o evento tem programacao, nula se nao tem. */
    private static SessaoEvento sessao(List<SessaoEvento> todas, Long sessaoId) {
        if (todas.isEmpty()) {
            if (sessaoId != null) {
                throw new NegocioException("SESSAO_INVALIDA",
                        "Este evento não tem programação: a presença vale para o evento todo.");
            }
            return null;
        }
        if (sessaoId == null) {
            throw new NegocioException("SESSAO_OBRIGATORIA", "Escolha a sessão da programação.");
        }
        return todas.stream().filter(s -> s.getId().equals(sessaoId)).findFirst()
                .orElseThrow(() -> new NegocioException("SESSAO_INVALIDA", "A sessão não pertence a este evento."));
    }

    /** Pela inscricao escolhida na busca, ou pelo codigo lido no QR code (aceita texto com o codigo dentro). */
    private InscricaoEvento localizar(Evento e, CheckinRequestDTO dto) {
        InscricaoEvento i = null;
        if (dto.inscricaoId() != null) {
            i = inscricoes.findById(dto.inscricaoId()).orElse(null);
        } else if (dto.codigo() != null && !dto.codigo().isBlank()) {
            String texto = dto.codigo().trim().toUpperCase();
            Matcher m = CODIGO.matcher(texto);
            i = inscricoes.findByCodigo(m.find() ? m.group() : texto).orElse(null);
        } else {
            throw new NegocioException("CHECKIN_SEM_INSCRICAO", "Leia o QR code ou escolha o participante.");
        }
        return i != null && i.getEvento().getId().equals(e.getId()) ? i : null;
    }

    static String motivo(StatusInscricao status) {
        return switch (status) {
            case PENDENTE_PAGAMENTO -> "Pagamento pendente: a inscrição ainda não foi confirmada.";
            case PENDENTE_APROVACAO -> "Aguardando aprovação do comprovante da categoria.";
            case LISTA_ESPERA -> "Inscrição na lista de espera.";
            case CANCELADA -> "Inscrição cancelada.";
            case RECUSADA -> "Inscrição recusada.";
            case CONFIRMADA -> "Inscrição confirmada.";
        };
    }

    private Map<Long, List<Presenca>> agrupar(Collection<Long> inscricaoIds) {
        if (inscricaoIds.isEmpty()) {
            return Map.of();
        }
        return repository.dasInscricoes(inscricaoIds).stream()
                .collect(Collectors.groupingBy(p -> p.getInscricao().getId()));
    }

    private static Map<Long, Integer> cargas(List<SessaoEvento> todas) {
        Map<Long, Integer> m = new LinkedHashMap<>();
        todas.forEach(s -> m.put(s.getId(), s.getCargaHoraria()));
        return m;
    }

    private static List<Long> sessoesPresentes(List<Presenca> presencas) {
        return presencas.stream().map(p -> p.getSessao() == null ? null : p.getSessao().getId())
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private static ParticipantePresencaDTO toDTO(InscricaoEvento i, List<Presenca> presencas, Long sessaoId,
            Map<Long, Integer> cargas) {
        Pessoa pessoa = i.getPessoa();
        Presenca naSessao = presencas.stream()
                .filter(p -> Objects.equals(p.getSessao() == null ? null : p.getSessao().getId(), sessaoId))
                .findFirst().orElse(null);
        return new ParticipantePresencaDTO(i.getId(), i.getCodigo(), pessoa.getNomeCompleto(),
                CpfUtils.mascarar(pessoa.getCpf()), i.getCategoria().getNome(), i.getStatus(),
                naSessao == null ? null : naSessao.getId(), naSessao == null ? null : naSessao.getDataHora(),
                naSessao == null ? null : naSessao.getMetodo(),
                naSessao == null || naSessao.getRegistradoPor() == null ? null : naSessao.getRegistradoPor().getNome(),
                CalculoFrequencia.percentual(cargas, sessoesPresentes(presencas)));
    }
}
