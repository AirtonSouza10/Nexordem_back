package com.nexordem.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dominio.EventosDominio;
import com.nexordem.email.ContextoEmail;
import com.nexordem.email.TemplateEmail;
import com.nexordem.entidade.ConfiguracaoEmailEvento;
import com.nexordem.entidade.EmailMensagem;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.ModeloEmail;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.enumerator.StatusPagamento;
import com.nexordem.repository.ConfiguracaoEmailEventoRepository;
import com.nexordem.repository.EventoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.ModeloEmailRepository;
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
    private final ModeloEmailRepository modelos;
    private final ConfiguracaoEmailEventoRepository configuracoes;
    private final ContextoEmail contexto;
    private final TemplateEmail template;
    private final FilaEmailService fila;

    @EventListener
    public void aoReceber(EventosDominio.InscricaoRecebida e) {
        processar(e.inscricaoId(), i -> {
            // confirmada direto: a confirmacao (com QR code) ja cobre
            if (i.getStatus() != StatusInscricao.CONFIRMADA && configuracao(i).isInscricaoRecebida()) {
                enfileirar(i, FinalidadeEmail.INSCRICAO_RECEBIDA, "RECEBIDA:" + i.getId() + ":" + i.getDataInscricao());
            }
        });
    }

    @EventListener
    public void aoConfirmar(EventosDominio.InscricaoConfirmada e) {
        processar(e.inscricaoId(), i -> {
            boolean pago = i.getValorFinal().signum() > 0 && pagamentos
                    .findByInscricaoIdOrderByCriadoEmDescIdDesc(i.getId()).stream()
                    .anyMatch(p -> p.getStatus() == StatusPagamento.CONFIRMADO);
            ConfiguracaoEmailEvento c = configuracao(i);
            if (pago ? !c.isPagamentoConfirmado() : !c.isConfirmacao()) {
                return;
            }
            enfileirar(i, pago ? FinalidadeEmail.PAGAMENTO_CONFIRMADO : FinalidadeEmail.CONFIRMACAO_INSCRICAO,
                    "CONFIRMADA:" + i.getId() + ":" + i.getConfirmadaEm());
        });
    }

    @EventListener
    public void aoPromover(EventosDominio.InscricaoPromovida e) {
        processar(e.inscricaoId(), i -> {
            // se ja ficou confirmada, o e-mail de confirmacao foi para a fila
            if (i.getStatus() != StatusInscricao.CONFIRMADA && configuracao(i).isVagaLiberada()) {
                enfileirar(i, FinalidadeEmail.VAGA_LIBERADA, "VAGA:" + i.getId() + ":" + LocalDateTime.now());
            }
        });
    }

    @EventListener
    public void aoCancelar(EventosDominio.InscricaoCancelada e) {
        processar(e.inscricaoId(), i -> {
            if (configuracao(i).isCancelamento()) {
                enfileirar(i, FinalidadeEmail.CANCELAMENTO, "CANCELADA:" + i.getId() + ":" + i.getCanceladaEm());
            }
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
            if (!c.isLembrete() || ev.getDataInicio().isAfter(agora.plusDays(c.getLembreteDiasAntes()))) {
                continue;
            }
            for (InscricaoEvento i : inscricoes.listarPorStatus(ev.getId(), Set.of(StatusInscricao.CONFIRMADA))) {
                try {
                    if (enfileirar(i, FinalidadeEmail.LEMBRETE, "LEMBRETE:" + i.getId() + ":" + ev.getDataInicio())) {
                        total++;
                    }
                } catch (RuntimeException ex) {
                    log.warn("Lembrete nao gerado para a inscricao {}: {}", i.getId(), ex.getMessage());
                }
            }
        }
        return total;
    }

    /**
     * Renderiza o modelo ativo da finalidade (o da unidade do evento, senao o do sistema) e grava na fila.
     * Devolve false quando nao ha e-mail, modelo ativo ou o mesmo e-mail ja foi gerado.
     */
    public boolean enfileirar(InscricaoEvento i, FinalidadeEmail finalidade, String chave) {
        String email = i.getPessoa().getEmail();
        if (email == null || email.isBlank()) {
            return false;
        }
        Evento ev = i.getEvento();
        List<ModeloEmail> candidatos = modelos.ativosPara(finalidade, ev.getUnidade().getId());
        if (candidatos.isEmpty()) {
            return false;
        }
        ModeloEmail modelo = candidatos.get(0);
        ContextoEmail.Contexto ctx = contexto.daInscricao(i, true);
        EmailMensagem m = new EmailMensagem();
        m.setEventoId(ev.getId());
        m.setInscricaoId(i.getId());
        m.setPessoaId(i.getPessoa().getId());
        m.setFinalidade(finalidade);
        m.setDestinatario(email.trim());
        m.setNomeDestinatario(i.getPessoa().getNomeCompleto());
        m.setAssunto(template.assunto(modelo.getAssunto(), ctx.valores()));
        m.setCorpoHtml(corpo(modelo, ctx));
        m.setChave(chave.length() > 150 ? chave.substring(0, 150) : chave);
        List<FilaEmailService.Anexo> anexos = m.getCorpoHtml().contains("cid:" + ContextoEmail.CID_QRCODE)
                ? List.of(new FilaEmailService.Anexo("QRCODE", i.getCodigo()))
                : List.of();
        return fila.enfileirar(m, anexos);
    }

    /**
     * Poe na fila o e-mail com o certificado em anexo (modelo CERTIFICADO da unidade ou do sistema).
     * @return false se a pessoa nao tem e-mail ou nao ha modelo ativo
     */
    public boolean enfileirarCertificado(com.nexordem.entidade.Certificado c, String urlValidacao) {
        String email = c.getPessoa().getEmail();
        if (email == null || email.isBlank()) {
            return false;
        }
        Evento ev = c.getEvento();
        List<ModeloEmail> candidatos = modelos.ativosPara(FinalidadeEmail.CERTIFICADO, ev.getUnidade().getId());
        if (candidatos.isEmpty()) {
            return false;
        }
        ModeloEmail modelo = candidatos.get(0);
        ContextoEmail.Contexto ctx = contexto.doCertificado(c, urlValidacao);
        EmailMensagem m = new EmailMensagem();
        m.setEventoId(ev.getId());
        m.setInscricaoId(c.getInscricao() == null ? null : c.getInscricao().getId());
        m.setPessoaId(c.getPessoa().getId());
        m.setFinalidade(FinalidadeEmail.CERTIFICADO);
        m.setDestinatario(email.trim());
        m.setNomeDestinatario(c.getNomeImpresso());
        m.setAssunto(template.assunto(modelo.getAssunto(), ctx.valores()));
        m.setCorpoHtml(corpo(modelo, ctx));
        // um envio por minuto por certificado (evita duplicar no clique repetido, mas permite reenviar depois)
        m.setChave("CERTIFICADO:" + c.getId() + ":" + LocalDateTime.now().withSecond(0).withNano(0));
        return fila.enfileirar(m, List.of(new FilaEmailService.Anexo("CERTIFICADO", String.valueOf(c.getId()))));
    }

    private ConfiguracaoEmailEvento configuracao(InscricaoEvento i) {
        Long id = i.getEvento().getId();
        return configuracoes.findById(id).orElseGet(() -> new ConfiguracaoEmailEvento(id));
    }

    private void processar(Long inscricaoId, java.util.function.Consumer<InscricaoEvento> acao) {
        try {
            inscricoes.findById(inscricaoId).ifPresent(acao);
        } catch (RuntimeException ex) {
            log.warn("E-mail automatico nao gerado para a inscricao {}: {}", inscricaoId, ex.getMessage());
        }
    }

    /** Modelo simples no layout padrao; modelo do editor visual como documento completo. */
    private String corpo(ModeloEmail modelo, ContextoEmail.Contexto ctx) {
        return modelo.isVisual()
                ? com.nexordem.mailing.email.ModeloVisualEvento.renderizar(modelo.getCorpoHtml(), ctx.valores(), ctx.brutos())
                : template.corpo(modelo.getCorpoHtml(), ctx.valores(), ctx.brutos(), ctx.marca());
    }
}
