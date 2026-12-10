package com.nexordem.mailing.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.nexordem.entidade.EmailMensagem;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.DestinatariosRequestDTO;
import com.nexordem.mailing.email.ContextoMailing;
import com.nexordem.mailing.email.MotorVariaveis;
import com.nexordem.mailing.email.SanitizadorHtmlEmail;
import com.nexordem.mailing.email.TextoPlano;
import com.nexordem.mailing.entidade.CampanhaEnvio;
import com.nexordem.mailing.entidade.CampanhaMailing;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.enumerator.StatusCampanha;
import com.nexordem.mailing.enumerator.StatusContato;
import com.nexordem.mailing.enumerator.StatusEnvioCampanha;
import com.nexordem.mailing.repository.CampanhaEnvioRepository;
import com.nexordem.mailing.repository.CampanhaMailingRepository;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.mailing.repository.SupressaoEmailRepository;
import com.nexordem.repository.EmailMensagemRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.service.FilaEmailService;

/**
 * Disparo das campanhas do mailing.
 * <ul>
 * <li>No disparo (agora ou no horario agendado) a lista de destinatarios e congelada em {@link CampanhaEnvio}.</li>
 * <li>A cada ciclo do agendador, cada campanha em envio coloca na fila de e-mails so o que cabe no limite da
 * unidade (por minuto e por hora). Assim pausar e cancelar valem quase na hora, e quem se descadastra depois do
 * disparo, mas antes de chegar a vez, fica de fora.</li>
 * <li>O resultado da fila (enviado ou falha depois das novas tentativas) volta para os destinatarios e a campanha
 * termina quando nao resta ninguem pendente.</li>
 * </ul>
 * Com mais de um processo no mesmo banco: a passagem AGENDADA → ENVIANDO e uma instrucao condicional (so um
 * processo consegue), a campanha e travada durante cada lote e os destinatarios sao lidos com
 * {@code for update skip locked}.
 */
@Service
public class DisparoCampanhaService {

    private static final Logger log = LoggerFactory.getLogger(DisparoCampanhaService.class);
    private static final SecureRandom ALEATORIO = new SecureRandom();
    static final String DESCADASTROU_DEPOIS = "Saiu da lista depois do disparo";

    private final CampanhaMailingRepository campanhas;
    private final CampanhaEnvioRepository envios;
    private final ContatoRepository contatos;
    private final SupressaoEmailRepository supressao;
    private final EmailMensagemRepository mensagens;
    private final UnidadeRepository unidades;
    private final DestinatariosCampanha destinatarios;
    private final ConfiguracaoMailingService configuracao;
    private final ContextoMailing contexto;
    private final FilaEmailService fila;
    private final RastreamentoMailingService rastreamento;
    private final TransactionTemplate tx;
    private final tools.jackson.databind.ObjectMapper json;

    @org.springframework.beans.factory.annotation.Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    private String dominioPadrao = "nexordem.local";

    @org.springframework.beans.factory.annotation.Value("${api.email.remetente:Nexordem <nao-responda@nexordem.local>}")
    void setRemetentePadrao(String remetente) {
        int a = remetente.lastIndexOf('@');
        if (a > 0) {
            dominioPadrao = remetente.substring(a + 1).replace(">", "").trim();
        }
    }

    public DisparoCampanhaService(CampanhaMailingRepository campanhas, CampanhaEnvioRepository envios,
            ContatoRepository contatos, SupressaoEmailRepository supressao, EmailMensagemRepository mensagens,
            UnidadeRepository unidades, DestinatariosCampanha destinatarios, ConfiguracaoMailingService configuracao,
            ContextoMailing contexto, FilaEmailService fila, PlatformTransactionManager transacoes,
            tools.jackson.databind.ObjectMapper json, RastreamentoMailingService rastreamento) {
        this.rastreamento = rastreamento;
        this.json = json;
        this.campanhas = campanhas;
        this.envios = envios;
        this.contatos = contatos;
        this.supressao = supressao;
        this.mensagens = mensagens;
        this.unidades = unidades;
        this.destinatarios = destinatarios;
        this.configuracao = configuracao;
        this.contexto = contexto;
        this.fila = fila;
        this.tx = new TransactionTemplate(transacoes);
    }

    // ------------------------------------------------------------------ disparo

    /** Congela os destinatarios e passa a campanha para ENVIANDO (ou CONCLUIDA, se ninguem recebe). */
    void congelar(CampanhaMailing c) {
        List<DestinatariosCampanha.Alvo> alvos = destinatarios.resolver(destinatariosDe(c));
        List<CampanhaEnvio> lista = new ArrayList<>(alvos.size());
        int recebem = 0;
        for (DestinatariosCampanha.Alvo a : alvos) {
            CampanhaEnvio e = new CampanhaEnvio();
            e.setCampanhaId(c.getId());
            e.setContatoId(a.contato() == null ? null : a.contato().getId());
            e.setEmail(a.email());
            e.setNome(a.nome());
            e.setTokenRastreio(token());
            if (a.recebe()) {
                recebem++;
            } else {
                e.setStatus(a.motivo() == DestinatariosCampanha.Motivo.DUPLICADO
                        ? StatusEnvioCampanha.IGNORADO_DUPLICADO
                        : StatusEnvioCampanha.IGNORADO_SUPRESSAO);
                e.setErro(motivo(a.motivo()));
            }
            lista.add(e);
        }
        envios.saveAll(lista);
        LocalDateTime agora = LocalDateTime.now();
        c.setTextoPlano(TextoPlano.gerar(SanitizadorHtmlEmail.limpar(c.getHtmlCompilado())));
        c.setTotalDestinatarios(recebem);
        c.setTotalIgnorados(alvos.size() - recebem);
        c.setTotalEnviados(0);
        c.setTotalFalhas(0);
        c.setIniciadaEm(agora);
        c.setPausadaEm(null);
        if (recebem == 0) {
            c.setStatus(StatusCampanha.CONCLUIDA);
            c.setConcluidaEm(agora);
        } else {
            c.setStatus(StatusCampanha.ENVIANDO);
        }
        campanhas.saveAndFlush(c);
    }

    static DestinatariosRequestDTO destinatariosDe(CampanhaMailing c) {
        return new DestinatariosRequestDTO(c.getUnidadeId(), c.getTipoDestinatario(), List.copyOf(c.getCategoriaIds()),
                List.copyOf(c.getContatoIds()), c.getEmailAvulso(), c.getNomeAvulso());
    }

    static String motivo(DestinatariosCampanha.Motivo m) {
        return switch (m) {
            case DESCADASTRADO -> "Descadastrado";
            case BOUNCE -> "E-mail devolvido (bounce)";
            case INVALIDO -> "E-mail inválido";
            case SUPRESSAO -> "Na lista de supressão";
            case DUPLICADO -> "E-mail repetido na lista";
        };
    }

    private static String token() {
        byte[] b = new byte[32];
        ALEATORIO.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    // ------------------------------------------------------------------ agendador

    /** Um ciclo completo: comeca as agendadas, alimenta a fila e atualiza o andamento. */
    public void ciclo() {
        try {
            int n = iniciarAgendadas();
            if (n > 0) {
                log.info("{} campanha(s) do mailing iniciada(s)", n);
            }
        } catch (RuntimeException e) {
            log.warn("Erro ao iniciar campanhas do mailing: {}", e.getMessage());
        }
        try {
            alimentarFila();
        } catch (RuntimeException e) {
            log.warn("Erro ao colocar campanhas do mailing na fila: {}", e.getMessage());
        }
    }

    /** Depois que a fila de e-mails rodou: copia os resultados e encerra as campanhas terminadas. */
    public void depoisDaFila() {
        try {
            sincronizar();
        } catch (RuntimeException e) {
            log.warn("Erro ao atualizar campanhas do mailing: {}", e.getMessage());
        }
    }

    public int iniciarAgendadas() {
        LocalDateTime agora = LocalDateTime.now();
        List<Long> ids = tx.execute(s -> campanhas.agendadasVencidas(agora));
        int n = 0;
        for (Long id : ids == null ? List.<Long>of() : ids) {
            try {
                Boolean ok = tx.execute(s -> {
                    if (campanhas.reservar(id, agora) == 0) {
                        return false; // outro processo pegou, ou foi cancelada/reagendada
                    }
                    congelar(campanhas.findById(id).orElseThrow());
                    return true;
                });
                if (Boolean.TRUE.equals(ok)) {
                    n++;
                }
            } catch (RuntimeException ex) {
                log.warn("Campanha {} do mailing nao iniciou: {}", id, ex.getMessage());
                tx.executeWithoutResult(s -> campanhas.findById(id).ifPresent(c -> {
                    c.setStatus(StatusCampanha.CONCLUIDA_COM_FALHAS);
                    c.setConcluidaEm(LocalDateTime.now());
                }));
            }
        }
        return n;
    }

    /** Coloca na fila de e-mails o proximo lote de cada campanha em envio. */
    public int alimentarFila() {
        List<Long> ids = tx.execute(s -> campanhas.findByStatusOrderByIniciadaEmAscIdAsc(StatusCampanha.ENVIANDO)
                .stream().map(CampanhaMailing::getId).toList());
        int total = 0;
        for (Long id : ids == null ? List.<Long>of() : ids) {
            try {
                Integer n = tx.execute(s -> lote(id));
                total += n == null ? 0 : n;
            } catch (RuntimeException ex) {
                log.warn("Lote da campanha {} do mailing falhou: {}", id, ex.getMessage());
            }
        }
        return total;
    }

    private int lote(Long id) {
        CampanhaMailing c = campanhas.travar(id).orElse(null);
        if (c == null || c.getStatus() != StatusCampanha.ENVIANDO) {
            return 0;
        }
        int vagas = vagas(c.getUnidadeId());
        if (vagas <= 0) {
            return 0;
        }
        List<CampanhaEnvio> lote = envios.findAllById(envios.proximos(id, vagas));
        if (lote.isEmpty()) {
            return 0;
        }
        String unidadeNome = unidades.findById(c.getUnidadeId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", c.getUnidadeId())).getNome();
        Map<Long, Contato> porId = contatos
                .findAllById(lote.stream().map(CampanhaEnvio::getContatoId).filter(Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(Contato::getId, Function.identity()));
        Set<String> suprimidos = new HashSet<>(
                supressao.suprimidos(c.getUnidadeId(), lote.stream().map(CampanhaEnvio::getEmail).toList()));
        int n = 0;
        Map<String, Long> links = new java.util.HashMap<>();
        for (CampanhaEnvio e : lote) {
            Contato ct = e.getContatoId() == null ? null : porId.get(e.getContatoId());
            boolean saiu = (e.getContatoId() != null && (ct == null || ct.getStatus() != StatusContato.ATIVO))
                    || suprimidos.contains(e.getEmail());
            if (saiu) {
                e.setStatus(StatusEnvioCampanha.IGNORADO_SUPRESSAO);
                e.setErro(DESCADASTROU_DEPOIS);
                continue;
            }
            ContextoMailing.Contexto ctx = contexto.doContato(ct != null ? ct : avulso(c, e), unidadeNome,
                    e.getTokenRastreio());
            EmailMensagem m = new EmailMensagem();
            m.setFinalidade(FinalidadeEmail.MAILING);
            m.setUnidadeId(c.getUnidadeId());
            m.setDestinatario(e.getEmail());
            m.setNomeDestinatario(e.getNome() == null || e.getNome().isBlank() ? null : e.getNome());
            String assunto = MotorVariaveis.texto(c.getAssunto(), ctx.valores());
            m.setAssunto(assunto.length() > 250 ? assunto.substring(0, 250) : assunto);
            m.setCorpoHtml(rastreamento.aplicar(c, e,
                    EditorEmailService.renderizar(c.getHtmlCompilado(), c.getPreHeader(), ctx), links));
            m.setRemetenteNome(c.getRemetenteNome());
            m.setResponderPara(c.getResponderPara());
            m.setRemetenteEmail(c.getRemetenteEmail());
            m.setCabecalhos(cabecalhos(c, e));
            fila.enfileirar(m, List.of());
            e.setEmailMensagemId(m.getId());
            n++;
        }
        envios.saveAll(lote);
        return n;
    }

    /**
     * Descadastro em um clique (RFC 8058: o provedor faz POST no endereco), mais o link da pagina, e um
     * Message-ID proprio para relacionar retornos (bounces) ao destinatario.
     */
    String cabecalhos(CampanhaMailing c, CampanhaEnvio e) {
        String umClique = apiUrl + "/api/v1/publico/mailing/descadastro/" + e.getTokenRastreio() + "/um-clique";
        String dominio = c.getRemetenteEmail() != null ? c.getRemetenteEmail().substring(c.getRemetenteEmail().indexOf('@') + 1)
                : dominioPadrao;
        Map<String, String> h = new java.util.LinkedHashMap<>();
        h.put("List-Unsubscribe", "<" + umClique + ">");
        h.put("List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
        h.put("Message-ID", "<mailing." + c.getId() + "." + e.getId() + "." + e.getTokenRastreio().substring(0, 8)
                + "@" + dominio + ">");
        h.put("X-Nexordem-Campanha", String.valueOf(c.getId()));
        return json.writeValueAsString(h);
    }

    /** Quantas mensagens a unidade ainda pode por na fila agora (limite por minuto e por hora). */
    public int vagas(Long unidadeId) {
        var cfg = configuracao.limites(unidadeId);
        LocalDateTime agora = LocalDateTime.now();
        long naFila = envios.naFila(unidadeId);
        long minuto = mensagens.countByUnidadeIdAndFinalidadeAndEnviadoEmAfter(unidadeId, FinalidadeEmail.MAILING,
                agora.minusMinutes(1));
        long hora = mensagens.countByUnidadeIdAndFinalidadeAndEnviadoEmAfter(unidadeId, FinalidadeEmail.MAILING,
                agora.minusHours(1));
        return (int) Math.max(0,
                Math.min(cfg.limitePorMinuto() - minuto - naFila, cfg.limitePorHora() - hora - naFila));
    }

    private static Contato avulso(CampanhaMailing c, CampanhaEnvio e) {
        Contato x = new Contato();
        x.setUnidadeId(c.getUnidadeId());
        x.setEmail(e.getEmail());
        x.setEmailNormalizado(e.getEmail());
        x.setNome(e.getNome() == null ? "" : e.getNome());
        return x;
    }

    /** Copia o resultado da fila para os destinatarios, recalcula os totais e encerra as campanhas terminadas. */
    public void sincronizar() {
        List<Long> ids = tx.execute(s -> {
            envios.sincronizar();
            return campanhas.emAndamento(List.of(StatusCampanha.ENVIANDO, StatusCampanha.PAUSADA),
                    LocalDateTime.now().minusDays(1));
        });
        for (Long id : ids == null ? List.<Long>of() : ids) {
            tx.executeWithoutResult(s -> campanhas.travar(id).ifPresent(this::atualizarTotais));
        }
    }

    /** Totais pelos destinatarios; sem ninguem pendente, a campanha em envio (ou pausada) termina. */
    void atualizarTotais(CampanhaMailing c) {
        Map<StatusEnvioCampanha, Long> n = contagem(c.getId());
        c.setTotalEnviados(n.get(StatusEnvioCampanha.ENVIADO).intValue());
        c.setTotalFalhas(n.get(StatusEnvioCampanha.FALHA).intValue());
        c.setTotalIgnorados((int) (n.get(StatusEnvioCampanha.IGNORADO_SUPRESSAO)
                + n.get(StatusEnvioCampanha.IGNORADO_DUPLICADO)));
        if ((c.getStatus() == StatusCampanha.ENVIANDO || c.getStatus() == StatusCampanha.PAUSADA)
                && n.get(StatusEnvioCampanha.PENDENTE) == 0) {
            c.setStatus(c.getTotalFalhas() > 0 ? StatusCampanha.CONCLUIDA_COM_FALHAS : StatusCampanha.CONCLUIDA);
            c.setConcluidaEm(LocalDateTime.now());
            c.setPausadaEm(null);
        }
    }

    Map<StatusEnvioCampanha, Long> contagem(Long campanhaId) {
        Map<StatusEnvioCampanha, Long> n = new EnumMap<>(StatusEnvioCampanha.class);
        for (StatusEnvioCampanha s : StatusEnvioCampanha.values()) {
            n.put(s, 0L);
        }
        for (Object[] linha : envios.contarPorStatus(campanhaId)) {
            n.put((StatusEnvioCampanha) linha[0], (Long) linha[1]);
        }
        return n;
    }

    // ------------------------------------------------------------------ pausa e cancelamento

    /** Chamado com a campanha travada. */
    void pausar(CampanhaMailing c) {
        if (c.getStatus() != StatusCampanha.ENVIANDO) {
            throw new NegocioException("CAMPANHA_STATUS", "Só dá para pausar uma campanha em envio.");
        }
        envios.tirarDaFila(c.getId());
        envios.desvincularCancelados(c.getId());
        c.setStatus(StatusCampanha.PAUSADA);
        c.setPausadaEm(LocalDateTime.now());
    }

    void retomar(CampanhaMailing c) {
        if (c.getStatus() != StatusCampanha.PAUSADA) {
            throw new NegocioException("CAMPANHA_STATUS", "Só dá para retomar uma campanha pausada.");
        }
        c.setStatus(StatusCampanha.ENVIANDO);
        c.setPausadaEm(null);
    }

    void cancelar(CampanhaMailing c) {
        switch (c.getStatus()) {
            case AGENDADA -> c.setStatus(StatusCampanha.CANCELADA);
            case ENVIANDO, PAUSADA -> {
                envios.tirarDaFila(c.getId());
                envios.desvincularCancelados(c.getId());
                envios.cancelarPendentes(c.getId());
                c.setStatus(StatusCampanha.CANCELADA);
                c.setPausadaEm(null);
                atualizarTotais(c);
            }
            default -> throw new NegocioException("CAMPANHA_STATUS",
                    "Só dá para cancelar uma campanha agendada, em envio ou pausada.");
        }
        c.setConcluidaEm(LocalDateTime.now());
    }
}
