package com.nexordem.mailing.service;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.CalendarioCampanhaDTO;
import com.nexordem.mailing.dto.HistoricoContatoDTO;
import com.nexordem.mailing.dto.RelatorioCampanhaDTO;
import com.nexordem.mailing.dto.VisaoGeralMailingDTO;
import com.nexordem.mailing.entidade.CampanhaMailing;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.enumerator.StatusCampanha;
import com.nexordem.mailing.enumerator.StatusEnvioCampanha;
import com.nexordem.mailing.repository.CampanhaMailingRepository;
import com.nexordem.mailing.repository.ContatoRepository;

/** Relatorios do mailing: por campanha, visao geral da unidade, calendario e historico do contato. */
@Service
@Transactional(readOnly = true)
public class RelatoriosMailingService {

    /** Ate este intervalo desde o inicio do envio a linha do tempo vem por hora. */
    static final int HORAS_DETALHADAS = 72;
    private static final int MAX_DIAS_LINHA = 90;
    private static final String DISPARADAS = "('ENVIANDO','PAUSADA','CONCLUIDA','CONCLUIDA_COM_FALHAS','CANCELADA')";

    private final NamedParameterJdbcTemplate jdbc;
    private final CampanhaMailingRepository campanhas;
    private final ContatoRepository contatos;
    private final MailingAcessoService acesso;

    public RelatoriosMailingService(NamedParameterJdbcTemplate jdbc, CampanhaMailingRepository campanhas,
            ContatoRepository contatos, MailingAcessoService acesso) {
        this.jdbc = jdbc;
        this.campanhas = campanhas;
        this.contatos = contatos;
        this.acesso = acesso;
    }

    // ------------------------------------------------------------------ campanha

    public RelatorioCampanhaDTO campanha(Long id) {
        CampanhaMailing c = campanhas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Campanha", id));
        acesso.exigir(c.getUnidadeId());
        MapSqlParameterSource p = new MapSqlParameterSource("c", id);
        Map<String, Object> t = jdbc.queryForMap("""
                select count(*) filter (where status not in ('IGNORADO_SUPRESSAO','IGNORADO_DUPLICADO')) as destinatarios,
                  count(*) filter (where status = 'ENVIADO') as enviados,
                  count(*) filter (where status = 'FALHA') as falhas,
                  count(*) filter (where status in ('IGNORADO_SUPRESSAO','IGNORADO_DUPLICADO')) as ignorados,
                  count(aberto_em) as abertos, coalesce(sum(total_aberturas), 0) as aberturas,
                  count(clicado_em) as clicaram, coalesce(sum(total_cliques), 0) as cliques,
                  count(descadastrado_em) as descadastros, count(bounce_em) as bounces,
                  max(greatest(aberto_em, clicado_em)) as ultimo
                from mailing_campanha_envio where campanha_id = :c""", p);
        long enviados = n(t.get("enviados"));
        long abertos = n(t.get("abertos"));
        long clicaram = n(t.get("clicaram"));
        long descadastros = n(t.get("descadastros"));

        String granularidade = "HORA";
        List<RelatorioCampanhaDTO.Ponto> linha = List.of();
        if (c.getIniciadaEm() != null) {
            LocalDateTime ultimo = t.get("ultimo") == null ? c.getIniciadaEm()
                    : ((Timestamp) t.get("ultimo")).toLocalDateTime();
            boolean porHora = Duration.between(c.getIniciadaEm(), ultimo).toHours() < HORAS_DETALHADAS;
            granularidade = porHora ? "HORA" : "DIA";
            linha = linhaDoTempo(id, c.getIniciadaEm(), ultimo, porHora);
        }

        List<RelatorioCampanhaDTO.Link> links = jdbc.query("""
                select l.id, l.url, l.total_cliques,
                  (select count(distinct k.campanha_envio_id) from mailing_clique_link k where k.link_id = l.id) as pessoas
                from mailing_campanha_link l where l.campanha_id = :c
                order by l.total_cliques desc, l.id limit 10""", p,
                (rs, i) -> new RelatorioCampanhaDTO.Link(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getLong(4)));

        return new RelatorioCampanhaDTO(id, c.isRastrearAberturas(), c.isRastrearCliques(), n(t.get("destinatarios")),
                enviados, n(t.get("falhas")), n(t.get("ignorados")), abertos, n(t.get("aberturas")), clicaram,
                n(t.get("cliques")), descadastros, n(t.get("bounces")), taxa(abertos, enviados),
                taxa(clicaram, enviados), taxa(clicaram, abertos), taxa(descadastros, enviados), granularidade, linha,
                links);
    }

    /** Aberturas e cliques unicos (primeira vez de cada destinatario) por hora ou por dia, com os zeros. */
    List<RelatorioCampanhaDTO.Ponto> linhaDoTempo(Long campanhaId, LocalDateTime inicio, LocalDateTime ultimo,
            boolean porHora) {
        ChronoUnit unidade = porHora ? ChronoUnit.HOURS : ChronoUnit.DAYS;
        LocalDateTime de = inicio.truncatedTo(unidade);
        LocalDateTime ate = ultimo.truncatedTo(unidade);
        if (porHora) {
            // pelo menos as primeiras 24 horas, para o grafico nao ficar com uma barra so
            LocalDateTime minimo = de.plusHours(23);
            ate = ate.isBefore(minimo) ? minimo : ate;
        } else if (ChronoUnit.DAYS.between(de, ate) >= MAX_DIAS_LINHA) {
            ate = de.plusDays(MAX_DIAS_LINHA - 1);
        }
        String trunc = porHora ? "hour" : "day";
        MapSqlParameterSource p = new MapSqlParameterSource("c", campanhaId);
        Map<LocalDateTime, Long> aberturas = contar(
                "select date_trunc('" + trunc + "', aberto_em), count(*) from mailing_campanha_envio"
                        + " where campanha_id = :c and aberto_em is not null group by 1", p);
        Map<LocalDateTime, Long> cliques = contar(
                "select date_trunc('" + trunc + "', clicado_em), count(*) from mailing_campanha_envio"
                        + " where campanha_id = :c and clicado_em is not null group by 1", p);
        List<RelatorioCampanhaDTO.Ponto> pontos = new ArrayList<>();
        for (LocalDateTime x = de; !x.isAfter(ate); x = x.plus(1, unidade)) {
            pontos.add(new RelatorioCampanhaDTO.Ponto(x, aberturas.getOrDefault(x, 0L), cliques.getOrDefault(x, 0L)));
        }
        return pontos;
    }

    private Map<LocalDateTime, Long> contar(String sql, MapSqlParameterSource p) {
        Map<LocalDateTime, Long> m = new HashMap<>();
        jdbc.query(sql, p, rs -> {
            m.put(rs.getTimestamp(1).toLocalDateTime(), rs.getLong(2));
        });
        return m;
    }

    // ------------------------------------------------------------------ visao geral

    public VisaoGeralMailingDTO visaoGeral(Long unidadeId, int dias) {
        acesso.exigir(unidadeId);
        int d = Math.clamp(dias, 7, 365);
        LocalDate hoje = LocalDate.now();
        LocalDate primeiro = hoje.minusDays(d - 1L);
        MapSqlParameterSource p = new MapSqlParameterSource("u", unidadeId).addValue("desde",
                Timestamp.valueOf(primeiro.atStartOfDay()));

        Map<String, Object> ct = jdbc.queryForMap("""
                select count(*) filter (where status = 'ATIVO') as ativos,
                  count(*) filter (where criado_em >= :desde) as novos,
                  count(*) filter (where descadastrado_em >= :desde) as descadastros
                from mailing_contato where unidade_id = :u""", p);
        Map<String, Object> cp = jdbc.queryForMap("""
                select count(*) as campanhas, coalesce(sum(total_enviados), 0) as enviados,
                  coalesce(sum(total_enviados) filter (where rastrear_aberturas), 0) as base_aberturas,
                  coalesce(sum(total_aberturas) filter (where rastrear_aberturas), 0) as aberturas,
                  coalesce(sum(total_enviados) filter (where rastrear_cliques), 0) as base_cliques,
                  coalesce(sum(total_cliques) filter (where rastrear_cliques), 0) as cliques
                from mailing_campanha where unidade_id = :u and iniciada_em >= :desde and status in """ + DISPARADAS,
                p);

        List<VisaoGeralMailingDTO.CampanhaRecente> recentes = jdbc.query("""
                select id, nome, status, iniciada_em, total_enviados, total_aberturas, total_cliques,
                  rastrear_aberturas, rastrear_cliques
                from mailing_campanha where unidade_id = :u and iniciada_em is not null and status in """ + DISPARADAS
                + " order by iniciada_em desc limit 6", p,
                (rs, i) -> new VisaoGeralMailingDTO.CampanhaRecente(rs.getLong(1), rs.getString(2),
                        StatusCampanha.valueOf(rs.getString(3)), rs.getTimestamp(4).toLocalDateTime(), rs.getLong(5),
                        rs.getLong(6), rs.getLong(7), rs.getBoolean(8), rs.getBoolean(9)));
        List<VisaoGeralMailingDTO.CampanhaAgendada> proximas = jdbc.query("""
                select id, nome, assunto, agendada_para from mailing_campanha
                where unidade_id = :u and status = 'AGENDADA' order by agendada_para limit 6""", p,
                (rs, i) -> new VisaoGeralMailingDTO.CampanhaAgendada(rs.getLong(1), rs.getString(2), rs.getString(3),
                        rs.getTimestamp(4).toLocalDateTime()));
        List<VisaoGeralMailingDTO.Categoria> categorias = jdbc.query("""
                select c.id, c.nome, c.cor,
                  count(ct.id) filter (where ct.status = 'ATIVO') as ativos,
                  count(ct.id) filter (where ct.criado_em >= :desde) as novos
                from mailing_categoria c left join mailing_contato ct on ct.categoria_id = c.id
                where c.unidade_id = :u and c.ativo
                group by c.id, c.nome, c.cor order by ativos desc, c.nome""", p,
                (rs, i) -> new VisaoGeralMailingDTO.Categoria(rs.getLong(1), rs.getString(2), rs.getString(3),
                        rs.getLong(4), rs.getLong(5)));

        Map<LocalDate, long[]> porDia = new HashMap<>();
        jdbc.query("""
                select cast(criado_em as date), count(*) from mailing_contato
                where unidade_id = :u and criado_em >= :desde group by 1""", p,
                rs -> {
                    porDia.computeIfAbsent(rs.getDate(1).toLocalDate(), k -> new long[2])[0] = rs.getLong(2);
                });
        jdbc.query("""
                select cast(descadastrado_em as date), count(*) from mailing_contato
                where unidade_id = :u and descadastrado_em >= :desde group by 1""", p,
                rs -> {
                    porDia.computeIfAbsent(rs.getDate(1).toLocalDate(), k -> new long[2])[1] = rs.getLong(2);
                });
        List<VisaoGeralMailingDTO.Dia> serie = new ArrayList<>(d);
        for (LocalDate x = primeiro; !x.isAfter(hoje); x = x.plusDays(1)) {
            long[] v = porDia.getOrDefault(x, new long[2]);
            serie.add(new VisaoGeralMailingDTO.Dia(x, v[0], v[1]));
        }

        return new VisaoGeralMailingDTO(d, n(ct.get("ativos")), n(ct.get("novos")), n(ct.get("descadastros")),
                n(cp.get("campanhas")), n(cp.get("enviados")),
                taxa(n(cp.get("aberturas")), n(cp.get("base_aberturas"))),
                taxa(n(cp.get("cliques")), n(cp.get("base_cliques"))), recentes, proximas, categorias, serie);
    }

    // ------------------------------------------------------------------ calendario

    /** Agendadas pela data marcada; as ja disparadas pelo inicio do envio. Intervalo de ate 3 meses. */
    public List<CalendarioCampanhaDTO> calendario(Long unidadeId, LocalDate de, LocalDate ate) {
        acesso.exigir(unidadeId);
        if (de == null || ate == null || ate.isBefore(de) || ChronoUnit.DAYS.between(de, ate) > 93) {
            throw new NegocioException("PERIODO_INVALIDO", "Escolha um período de até 3 meses.");
        }
        MapSqlParameterSource p = new MapSqlParameterSource("u", unidadeId)
                .addValue("de", Timestamp.valueOf(de.atStartOfDay()))
                .addValue("ate", Timestamp.valueOf(ate.plusDays(1).atStartOfDay()));
        return jdbc.query("""
                select id, nome, assunto, status, coalesce(iniciada_em, agendada_para) as data, total_destinatarios
                from mailing_campanha
                where unidade_id = :u and status <> 'RASCUNHO'
                  and coalesce(iniciada_em, agendada_para) >= :de and coalesce(iniciada_em, agendada_para) < :ate
                order by data, id""", p,
                (rs, i) -> new CalendarioCampanhaDTO(rs.getLong(1), rs.getString(2), rs.getString(3),
                        StatusCampanha.valueOf(rs.getString(4)), rs.getTimestamp(5).toLocalDateTime(), rs.getInt(6)));
    }

    // ------------------------------------------------------------------ contato

    /** Campanhas que o contato recebeu, da mais recente para a mais antiga. */
    public List<HistoricoContatoDTO> historicoContato(Long contatoId) {
        Contato ct = contatos.findById(contatoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Contato", contatoId));
        acesso.exigir(ct.getUnidadeId());
        return jdbc.query("""
                select c.id, c.nome, c.assunto, e.status, e.enviado_em, e.aberto_em, e.total_aberturas,
                  e.clicado_em, e.total_cliques, e.descadastrado_em, e.bounce_em
                from mailing_campanha_envio e join mailing_campanha c on c.id = e.campanha_id
                where e.contato_id = :ct
                order by coalesce(e.enviado_em, c.iniciada_em) desc nulls last, e.id desc limit 100""",
                new MapSqlParameterSource("ct", contatoId),
                (rs, i) -> new HistoricoContatoDTO(rs.getLong(1), rs.getString(2), rs.getString(3),
                        StatusEnvioCampanha.valueOf(rs.getString(4)), data(rs.getTimestamp(5)),
                        data(rs.getTimestamp(6)), rs.getInt(7), data(rs.getTimestamp(8)), rs.getInt(9),
                        data(rs.getTimestamp(10)), data(rs.getTimestamp(11))));
    }

    // ------------------------------------------------------------------

    /** Percentual com uma casa decimal. */
    static double taxa(long parte, long total) {
        return total <= 0 ? 0 : Math.round(parte * 1000.0 / total) / 10.0;
    }

    private static long n(Object o) {
        return o == null ? 0 : ((Number) o).longValue();
    }

    private static LocalDateTime data(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }
}
