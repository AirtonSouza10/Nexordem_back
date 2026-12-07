package com.nexordem.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.ElegivelCertificadoDTO;
import com.nexordem.email.ContextoEmail;
import com.nexordem.dto.RelatorioEventoDTO;
import com.nexordem.dto.RelatorioEventoDTO.CertificadosPorTipo;
import com.nexordem.dto.RelatorioEventoDTO.DescontoConcedido;
import com.nexordem.dto.RelatorioEventoDTO.Financeiro;
import com.nexordem.dto.RelatorioEventoDTO.Indicadores;
import com.nexordem.dto.RelatorioEventoDTO.InscricoesNoDia;
import com.nexordem.dto.RelatorioEventoDTO.PorCategoria;
import com.nexordem.dto.RelatorioEventoDTO.PresencaSessao;
import com.nexordem.dto.ResultadoPrecoDTO;
import com.nexordem.entidade.Certificado;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.Pagamento;
import com.nexordem.entidade.SessaoEvento;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.StatusCertificado;
import com.nexordem.enumerator.StatusEmail;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.enumerator.StatusPagamento;
import com.nexordem.enumerator.TipoCertificado;
import com.nexordem.repository.CertificadoRepository;
import com.nexordem.repository.EmailMensagemRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.PagamentoRepository;
import com.nexordem.repository.PresencaRepository;
import com.nexordem.repository.SessaoEventoRepository;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.service.ExportacaoService.Arquivo;
import com.nexordem.utils.PlanilhaXlsx;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Numeros do evento para o painel e os relatorios: inscricoes por situacao e categoria, arrecadacao prevista x
 * confirmada, descontos concedidos (pelo retrato salvo em cada inscricao), presenca por sessao e certificados.
 */
@Service
@RequiredArgsConstructor
public class RelatorioEventoService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final InscricaoEventoRepository inscricoes;
    private final PagamentoRepository pagamentos;
    private final PresencaRepository presencas;
    private final SessaoEventoRepository sessoes;
    private final CertificadoRepository certificados;
    private final EmailMensagemRepository emails;
    private final CertificadoService certificadoService;
    private final AuditoriaService auditoria;
    private final ObjectMapper json;

    @Transactional(readOnly = true)
    public RelatorioEventoDTO relatorio(Long eventoId) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        return montar(e);
    }

    /** Planilha com uma aba por relatorio. */
    @Transactional
    public Arquivo exportar(Long eventoId) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        RelatorioEventoDTO r = montar(e);
        try (PlanilhaXlsx p = new PlanilhaXlsx()) {
            Indicadores i = r.indicadores();
            Financeiro f = r.financeiro();
            List<List<Object>> resumo = new ArrayList<>();
            resumo.add(List.of("Evento", e.getTitulo()));
            resumo.add(List.of("Inscritos (ocupando vaga)", i.inscritos()));
            resumo.add(List.of("Confirmados", i.confirmados()));
            resumo.add(List.of("Aguardando pagamento", i.pendentesPagamento()));
            resumo.add(List.of("Aguardando comprovante", i.pendentesAprovacao()));
            resumo.add(List.of("Lista de espera", i.listaEspera()));
            resumo.add(List.of("Cancelados ou recusados", i.cancelados()));
            resumo.add(linha("Capacidade", i.capacidade() == null ? "Sem limite" : i.capacidade()));
            resumo.add(List.of("Presentes", i.presentes()));
            resumo.add(List.of("Elegíveis ao certificado", i.elegiveisCertificado()));
            resumo.add(List.of("Certificados válidos", i.certificadosValidos()));
            resumo.add(List.of("Certificados revogados", i.certificadosRevogados()));
            resumo.add(List.of("E-mails enviados", i.emailsEnviados()));
            resumo.add(List.of("E-mails com falha", i.emailsComFalha()));
            resumo.add(List.of("Arrecadação prevista", f.previsto()));
            resumo.add(List.of("Arrecadação confirmada", f.confirmado()));
            resumo.add(List.of("A receber", f.aReceber()));
            resumo.add(List.of("Descontos concedidos", f.descontos()));
            resumo.add(List.of("Isentos", f.isentos()));
            p.aba("Resumo", List.of("Indicador", "Valor"), resumo, null);

            p.aba("Por categoria", List.of("Categoria", "Inscritos", "Confirmados", "Previsto", "Confirmado",
                    "Descontos"), r.porCategoria().stream().map(c -> List.<Object>of(c.categoria(), c.inscritos(),
                            c.confirmados(), c.previsto(), c.confirmado(), c.descontos())).toList(), null);
            p.aba("Descontos", List.of("Regra", "Tipo", "Usos", "Total concedido"), r.descontos().stream()
                    .map(d -> List.<Object>of(d.regra(), d.tipo(), d.usos(), d.total())).toList(), null);
            p.aba("Presença por sessão", List.of("Sessão", "Início", "Presentes", "Confirmados", "%"),
                    r.presencaPorSessao().stream().map(s -> linha(s.titulo(), s.inicio(), s.presentes(),
                            s.confirmados(), s.percentual())).toList(), null);
            p.aba("Certificados", List.of("Tipo", "Válidos", "Revogados", "Enviados por e-mail"),
                    r.certificados().stream().map(c -> List.<Object>of(c.tipo(), c.validos(), c.revogados(),
                            c.enviadosPorEmail())).toList(), null);
            List<List<Object>> emitidos = new ArrayList<>();
            for (Certificado c : certificados.todosDoEvento(e.getId())) {
                if (c.getStatus() == StatusCertificado.SUBSTITUIDO) {
                    continue;
                }
                emitidos.add(linha(c.getCodigoValidacao(), c.getNomeImpresso(), nomeTipo(c.getTipo()),
                        c.getStatus() == StatusCertificado.VALIDO ? "Válido" : "Revogado",
                        ContextoEmail.cargaHoraria(c.getCargaHoraria()), c.getEmitidoEm(), c.getEnviadoPorEmailEm()));
            }
            p.aba("Certificados emitidos", List.of("Código", "Nome", "Tipo", "Situação", "Carga horária",
                    "Emitido em", "Enviado por e-mail em"), emitidos, null);
            p.aba("Inscrições por dia", List.of("Dia", "Inscrições"), r.inscricoesPorDia().stream()
                    .map(d -> List.<Object>of(d.dia(), d.quantidade())).toList(), null);
            auditoria.registrar("Exportacao", eventoId, AcaoAuditoria.EXPORTACAO, null,
                    Map.of("tipo", "relatorio-evento", "eventoId", eventoId));
            return new Arquivo("relatorio-" + e.getSlug() + "-" + LocalDate.now() + ".xlsx", p.bytes());
        }
    }

    private RelatorioEventoDTO montar(Evento e) {
        Long id = e.getId();
        List<InscricaoEvento> todas = inscricoes.listarPorStatus(id, EnumSet.allOf(StatusInscricao.class));
        List<Pagamento> pags = pagamentos.doEvento(id);

        Map<String, Long> porStatus = new LinkedHashMap<>();
        for (StatusInscricao s : StatusInscricao.values()) {
            porStatus.put(s.name(), 0L);
        }
        Map<Long, BigDecimal> pagoPorInscricao = new HashMap<>();
        for (Pagamento p : pags) {
            if (p.getStatus() == StatusPagamento.CONFIRMADO) {
                pagoPorInscricao.merge(p.getInscricao().getId(), p.getValor(), BigDecimal::add);
            }
        }

        BigDecimal previsto = ZERO;
        BigDecimal aReceber = ZERO;
        BigDecimal descontos = ZERO;
        long isentos = 0;
        Map<String, long[]> catContagem = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, BigDecimal[]> catValores = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, Object[]> porRegra = new LinkedHashMap<>();
        Map<LocalDate, Long> porDia = new TreeMap<>();
        for (InscricaoEvento i : todas) {
            porStatus.merge(i.getStatus().name(), 1L, Long::sum);
            porDia.merge(i.getDataInscricao().toLocalDate(), 1L, Long::sum);
            if (!StatusInscricao.OCUPAM_VAGA.contains(i.getStatus())) {
                continue;
            }
            BigDecimal pago = pagoPorInscricao.getOrDefault(i.getId(), ZERO);
            previsto = previsto.add(valor(i.getValorFinal()));
            descontos = descontos.add(valor(i.getValorDesconto()));
            if (i.getStatus() == StatusInscricao.PENDENTE_PAGAMENTO) {
                aReceber = aReceber.add(valor(i.getValorFinal()).subtract(pago).max(ZERO));
            }
            if (i.isIsento()) {
                isentos++;
            }
            String cat = i.getCategoria().getNome();
            long[] cc = catContagem.computeIfAbsent(cat, k -> new long[2]);
            cc[0]++;
            if (i.getStatus() == StatusInscricao.CONFIRMADA) {
                cc[1]++;
            }
            BigDecimal[] cv = catValores.computeIfAbsent(cat, k -> new BigDecimal[] { ZERO, ZERO, ZERO });
            cv[0] = cv[0].add(valor(i.getValorFinal()));
            cv[1] = cv[1].add(pago);
            cv[2] = cv[2].add(valor(i.getValorDesconto()));
            for (ResultadoPrecoDTO.Desconto d : descontosAplicados(i)) {
                Object[] acc = porRegra.computeIfAbsent(d.nome() + "|" + d.tipo(),
                        k -> new Object[] { d.nome(), d.tipo() == null ? "" : d.tipo().name(), 0L, ZERO });
                acc[2] = (Long) acc[2] + 1;
                acc[3] = ((BigDecimal) acc[3]).add(valor(d.valorDesconto()));
            }
        }
        BigDecimal confirmado = pagoPorInscricao.values().stream().reduce(ZERO, BigDecimal::add);

        List<PorCategoria> porCategoria = catContagem.entrySet().stream().map(x -> {
            BigDecimal[] v = catValores.get(x.getKey());
            return new PorCategoria(x.getKey(), x.getValue()[0], x.getValue()[1], v[0], v[1], v[2]);
        }).toList();
        List<DescontoConcedido> regras = porRegra.values().stream()
                .map(a -> new DescontoConcedido((String) a[0], (String) a[1], (Long) a[2], (BigDecimal) a[3]))
                .sorted((a, b) -> b.total().compareTo(a.total())).toList();

        long confirmados = porStatus.get(StatusInscricao.CONFIRMADA.name());
        List<PresencaSessao> presencaSessoes = presencaPorSessao(e, confirmados);

        CertificadoService.Levantamento l = certificadoService.levantar(e);
        long presentes = l.participantes().stream()
                .filter(p -> p.frequencia() != null && p.frequencia() > 0).count();
        long elegiveis = l.participantes().stream().filter(ElegivelCertificadoDTO::elegivel).count();

        Map<TipoCertificado, long[]> certs = new LinkedHashMap<>();
        for (TipoCertificado t : TipoCertificado.values()) {
            certs.put(t, new long[3]);
        }
        long validos = 0;
        long revogados = 0;
        for (Certificado c : certificados.todosDoEvento(id)) {
            long[] x = certs.get(c.getTipo());
            if (c.getStatus() == StatusCertificado.VALIDO) {
                x[0]++;
                validos++;
                if (c.getEnviadoPorEmailEm() != null) {
                    x[2]++;
                }
            } else if (c.getStatus() == StatusCertificado.REVOGADO) {
                x[1]++;
                revogados++;
            }
        }
        List<CertificadosPorTipo> porTipo = certs.entrySet().stream()
                .filter(x -> x.getValue()[0] + x.getValue()[1] > 0)
                .map(x -> new CertificadosPorTipo(nomeTipo(x.getKey()), x.getValue()[0], x.getValue()[1],
                        x.getValue()[2]))
                .toList();

        Map<StatusEmail, Long> mails = new HashMap<>();
        for (Object[] linha : emails.contarPorStatus(id)) {
            mails.put((StatusEmail) linha[0], (Long) linha[1]);
        }

        long ocupam = StatusInscricao.OCUPAM_VAGA.stream().mapToLong(s -> porStatus.get(s.name())).sum();
        Long vagas = e.getCapacidade() == null ? null : Math.max(0, e.getCapacidade() - ocupam);
        Indicadores ind = new Indicadores(ocupam, confirmados,
                porStatus.get(StatusInscricao.PENDENTE_PAGAMENTO.name()),
                porStatus.get(StatusInscricao.PENDENTE_APROVACAO.name()),
                porStatus.get(StatusInscricao.LISTA_ESPERA.name()),
                porStatus.get(StatusInscricao.CANCELADA.name()) + porStatus.get(StatusInscricao.RECUSADA.name()),
                e.getCapacidade(), vagas, presentes, e.getFrequenciaMinimaCertificado(), elegiveis, validos,
                revogados, mails.getOrDefault(StatusEmail.ENVIADO, 0L), mails.getOrDefault(StatusEmail.FALHA, 0L));
        Financeiro fin = new Financeiro(e.isGratuito(), previsto, confirmado, aReceber, descontos, isentos);
        List<InscricoesNoDia> dias = porDia.entrySet().stream()
                .map(x -> new InscricoesNoDia(x.getKey(), x.getValue())).toList();
        return new RelatorioEventoDTO(ind, fin, porStatus, porCategoria, regras, presencaSessoes, porTipo, dias,
                LocalDateTime.now());
    }

    private List<PresencaSessao> presencaPorSessao(Evento e, long confirmados) {
        Map<Long, Long> contagem = new HashMap<>();
        for (Object[] linha : presencas.contarPorSessao(e.getId())) {
            contagem.put((Long) linha[0], (Long) linha[1]);
        }
        List<SessaoEvento> lista = sessoes.findByEventoIdOrderByOrdemAscInicioAscIdAsc(e.getId());
        List<PresencaSessao> r = new ArrayList<>();
        if (lista.isEmpty()) {
            long n = contagem.getOrDefault(null, 0L);
            r.add(new PresencaSessao(null, "Evento (sem programação)", e.getDataInicio(), n, confirmados,
                    percentual(n, confirmados)));
            return r;
        }
        for (SessaoEvento s : lista) {
            long n = contagem.getOrDefault(s.getId(), 0L);
            r.add(new PresencaSessao(s.getId(), s.getTitulo(), s.getInicio(), n, confirmados,
                    percentual(n, confirmados)));
        }
        return r;
    }

    private List<ResultadoPrecoDTO.Desconto> descontosAplicados(InscricaoEvento i) {
        if (i.getRegrasAplicadas() == null || i.getRegrasAplicadas().isBlank()) {
            return List.of();
        }
        try {
            return json.readValue(i.getRegrasAplicadas(), new TypeReference<List<ResultadoPrecoDTO.Desconto>>() {
            });
        } catch (RuntimeException ex) {
            return List.of(); // retrato antigo ou ilegivel: fica fora do relatorio de descontos
        }
    }

    static int percentual(long parte, long total) {
        return total == 0 ? 0 : (int) Math.round(parte * 100.0 / total);
    }

    private static BigDecimal valor(BigDecimal v) {
        return v == null ? ZERO : v;
    }

    private static List<Object> linha(Object... valores) {
        List<Object> l = new ArrayList<>();
        for (Object v : valores) {
            l.add(v);
        }
        return l;
    }

    static String nomeTipo(TipoCertificado t) {
        return switch (t) {
            case PARTICIPANTE -> "Participante";
            case PALESTRANTE -> "Palestrante";
            case ORGANIZADOR -> "Organização";
            case OUTRO -> "Equipe";
        };
    }
}
