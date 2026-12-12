package com.nexordem.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dominio.EventosDominio;
import com.nexordem.email.ContextoEmail;
import com.nexordem.email.ResolvedorTemplateEmail;
import com.nexordem.entidade.ConfiguracaoEmailEvento;
import com.nexordem.entidade.EmailMensagem;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.EventoEmailAutomatico;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.enumerator.StatusPagamento;
import com.nexordem.repository.ConfiguracaoEmailEventoRepository;
import com.nexordem.repository.EventoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.EventoEmailAutomaticoRepository;
import com.nexordem.repository.PagamentoRepository;

import lombok.RequiredArgsConstructor;

/**
 * E-mails automaticos das inscricoes. Escuta os eventos de dominio na mesma transacao: se a inscricao for
 * desfeita, o e-mail sai da fila junto. Uma falha aqui nunca derruba a inscricao (so fica no log).
 */
@Service
@RequiredArgsConstructor
public class EmailsAutomaticosService {

    private static final Logger log = LoggerFactory.getLogger(EmailsAutomaticosService.class);

    private final InscricaoEventoRepository inscricoes;
    private final PagamentoRepository pagamentos;
    private final EventoRepository eventos;
    private final ConfiguracaoEmailEventoRepository configuracoes;
    private final EventoEmailAutomaticoRepository automaticos;
    private final ResolvedorTemplateEmail resolvedor;
    private final ContextoEmail contexto;
    private final FilaEmailService fila;

    @EventListener
    public void aoReceber(EventosDominio.InscricaoRecebida e) {
        processar(e.inscricaoId(), i -> {
            // confirmada direto: a confirmacao (com QR code) ja cobre
            if (i.getStatus() == StatusInscricao.CONFIRMADA) {
                return;
            }
            FinalidadeEmailEvento f = switch (i.getStatus()) {
                case PENDENTE_PAGAMENTO -> FinalidadeEmailEvento.PENDENTE_PAGAMENTO;
                case LISTA_ESPERA -> FinalidadeEmailEvento.LISTA_ESPERA;
                default -> FinalidadeEmailEvento.INSCRICAO_RECEBIDA;
            };
            enfileirar(i, f, "RECEBIDA:" + i.getId() + ":" + i.getDataInscricao());
        });
    }

    @EventListener
    public void aoConfirmar(EventosDominio.InscricaoConfirmada e) {
        processar(e.inscricaoId(), i -> {
            boolean pago = i.getValorFinal().signum() > 0 && pagamentos
                    .findByInscricaoIdOrderByCriadoEmDescIdDesc(i.getId()).stream()
                    .anyMatch(p -> p.getStatus() == StatusPagamento.CONFIRMADO);
            enfileirar(i, pago ? FinalidadeEmailEvento.PAGAMENTO_CONFIRMADO : FinalidadeEmailEvento.CONFIRMACAO_INSCRICAO,
                    "CONFIRMADA:" + i.getId() + ":" + i.getConfirmadaEm());
        });
    }

    @EventListener
    public void aoPromover(EventosDominio.InscricaoPromovida e) {
        processar(e.inscricaoId(), i -> {
            // se ja ficou confirmada, o e-mail de confirmacao foi para a fila
            if (i.getStatus() != StatusInscricao.CONFIRMADA) {
                enfileirar(i, FinalidadeEmailEvento.VAGA_LIBERADA, "VAGA:" + i.getId() + ":" + LocalDateTime.now());
            }
        });
    }

    /**
     * Inscricao cancelada. Quando o cancelamento vem do evento cancelado, sai o e-mail "Evento cancelado" no lugar
     * do de inscricao cancelada (um e-mail so por pessoa).
     */
    @EventListener
    public void aoCancelar(EventosDominio.InscricaoCancelada e) {
        processar(e.inscricaoId(), i -> {
            FinalidadeEmailEvento f = i.getEvento().getStatus() == StatusEvento.CANCELADO
                    ? FinalidadeEmailEvento.CANCELAMENTO_EVENTO
                    : FinalidadeEmailEvento.CANCELAMENTO_INSCRICAO;
            enfileirar(i, f, "CANCELADA:" + i.getId() + ":" + i.getCanceladaEm());
        });
    }

    /** Lembretes: inscricoes confirmadas de eventos que comecam dentro do prazo configurado. */
    @Transactional
    public int enfileirarLembretes() {
        LocalDateTime agora = LocalDateTime.now();
        int total = 0;
        for (Evento ev : eventos.comecandoEntre(Set.of(StatusEvento.PUBLICADO, StatusEvento.INSCRICOES_ENCERRADAS),
                agora, agora.plusDays(30))) {
            ConfiguracaoEmailEvento c = configuracoes.findById(ev.getId())
                    .orElseGet(() -> new ConfiguracaoEmailEvento(ev.getId()));
            if (!ativo(ev.getId(), FinalidadeEmailEvento.LEMBRETE)
                    || ev.getDataInicio().isAfter(agora.plusDays(c.getLembreteDiasAntes()))) {
                continue;
            }
            for (InscricaoEvento i : inscricoes.listarPorStatus(ev.getId(), Set.of(StatusInscricao.CONFIRMADA))) {
                try {
                    if (enfileirar(i, FinalidadeEmailEvento.LEMBRETE, "LEMBRETE:" + i.getId() + ":" + ev.getDataInicio())) {
                        total++;
                    }
                } catch (RuntimeException ex) {
                    log.warn("Lembrete nao gerado para a inscricao {}: {}", i.getId(), ex.getMessage());
                }
            }
        }
        return total;
    }

    /** O e-mail automatico esta ligado no evento? Sem configuracao, todos estao. */
    public boolean ativo(Long eventoId, FinalidadeEmailEvento finalidade) {
        return automaticos.findById(new EventoEmailAutomatico.Chave(eventoId, finalidade))
                .map(EventoEmailAutomatico::isAtivo).orElse(true);
    }

    /**
     * Se o e-mail esta ligado no evento, renderiza o template escolhido (do evento, da unidade, do sistema ou o
     * modelo antigo) e grava na fila. Devolve false quando esta desligado, nao ha e-mail, nao ha template ou o
     * mesmo e-mail ja foi gerado.
     */
    public boolean enfileirar(InscricaoEvento i, FinalidadeEmailEvento finalidade, String chave) {
        String email = i.getPessoa().getEmail();
        if (email == null || email.isBlank()) {
            return false;
        }
        Evento ev = i.getEvento();
        if (!ativo(ev.getId(), finalidade)) {
            return false;
        }
        Optional<ResolvedorTemplateEmail.Resolucao> r = resolvedor.resolver(ev, finalidade);
        if (r.isEmpty()) {
            return false;
        }
        ContextoEmail.Contexto ctx = contexto.daInscricao(i, true);
        ResolvedorTemplateEmail.Renderizado pronto = resolvedor.renderizar(r.get(), ctx);
        EmailMensagem m = new EmailMensagem();
        m.setEventoId(ev.getId());
        m.setInscricaoId(i.getId());
        m.setPessoaId(i.getPessoa().getId());
        m.setFinalidade(finalidade.legado());
        m.setDestinatario(email.trim());
        m.setNomeDestinatario(i.getPessoa().getNomeCompleto());
        m.setAssunto(pronto.assunto());
        m.setCorpoHtml(pronto.html());
        m.setChave(chave.length() > 150 ? chave.substring(0, 150) : chave);
        List<FilaEmailService.Anexo> anexos = m.getCorpoHtml().contains("cid:" + ContextoEmail.CID_QRCODE)
                ? List.of(new FilaEmailService.Anexo("QRCODE", i.getCodigo()))
                : List.of();
        return fila.enfileirar(m, anexos);
    }

    /** Envio pedido pela equipe: nao depende do e-mail automatico estar ligado. */
    public boolean enfileirarCertificado(com.nexordem.entidade.Certificado c, String urlValidacao) {
        return enfileirarCertificado(c, urlValidacao, false);
    }

    /**
     * Poe na fila o e-mail com o certificado em anexo (template "Certificado disponivel" escolhido para o evento).
     * @param automatico true na emissao com envio: respeita o e-mail automatico desligado no evento
     * @return false se a pessoa nao tem e-mail, o envio automatico esta desligado ou nao ha template
     */
    public boolean enfileirarCertificado(com.nexordem.entidade.Certificado c, String urlValidacao,
            boolean automatico) {
        String email = c.getPessoa().getEmail();
        if (email == null || email.isBlank()) {
            return false;
        }
        Evento ev = c.getEvento();
        if (automatico && !ativo(ev.getId(), FinalidadeEmailEvento.CERTIFICADO_DISPONIVEL)) {
            return false;
        }
        Optional<ResolvedorTemplateEmail.Resolucao> r = resolvedor.resolver(ev,
                FinalidadeEmailEvento.CERTIFICADO_DISPONIVEL);
        if (r.isEmpty()) {
            return false;
        }
        ContextoEmail.Contexto ctx = contexto.doCertificado(c, urlValidacao);
        ResolvedorTemplateEmail.Renderizado pronto = resolvedor.renderizar(r.get(), ctx);
        EmailMensagem m = new EmailMensagem();
        m.setEventoId(ev.getId());
        m.setInscricaoId(c.getInscricao() == null ? null : c.getInscricao().getId());
        m.setPessoaId(c.getPessoa().getId());
        m.setFinalidade(FinalidadeEmail.CERTIFICADO);
        m.setDestinatario(email.trim());
        m.setNomeDestinatario(c.getNomeImpresso());
        m.setAssunto(pronto.assunto());
        m.setCorpoHtml(pronto.html());
        // um envio por minuto por certificado (evita duplicar no clique repetido, mas permite reenviar depois)
        m.setChave("CERTIFICADO:" + c.getId() + ":" + LocalDateTime.now().withSecond(0).withNano(0));
        return fila.enfileirar(m, List.of(new FilaEmailService.Anexo("CERTIFICADO", String.valueOf(c.getId()))));
    }

    private void processar(Long inscricaoId, java.util.function.Consumer<InscricaoEvento> acao) {
        try {
            inscricoes.findById(inscricaoId).ifPresent(acao);
        } catch (RuntimeException ex) {
            log.warn("E-mail automatico nao gerado para a inscricao {}: {}", inscricaoId, ex.getMessage());
        }
    }
}
