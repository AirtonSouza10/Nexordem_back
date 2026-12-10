package com.nexordem.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.nexordem.service.CampanhaEmailService;
import com.nexordem.service.EmailsAutomaticosService;
import com.nexordem.service.FilaEmailService;

import lombok.RequiredArgsConstructor;

/** Tarefas periodicas dos e-mails. Desligue com EMAIL_ENVIO_HABILITADO=false (os e-mails ficam na fila). */
@Component
@ConditionalOnProperty(name = "api.email.envio-habilitado", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class AgendadorEmails {

    private static final Logger log = LoggerFactory.getLogger(AgendadorEmails.class);

    private final FilaEmailService fila;
    private final EmailsAutomaticosService automaticos;
    private final CampanhaEmailService campanhas;
    private final com.nexordem.mailing.service.DisparoCampanhaService mailing;

    @Scheduled(fixedDelayString = "${api.email.intervalo-ms:15000}", initialDelay = 20000)
    public void enviarFila() {
        try {
            int iniciadas = campanhas.iniciarAgendadas();
            if (iniciadas > 0) {
                log.info("{} campanha(s) agendada(s) iniciada(s)", iniciadas);
            }
        } catch (RuntimeException e) {
            log.warn("Erro ao iniciar campanhas agendadas: {}", e.getMessage());
        }
        mailing.ciclo();
        try {
            fila.processarFila();
        } catch (RuntimeException e) {
            log.warn("Erro ao processar a fila de e-mails: {}", e.getMessage());
        }
        try {
            campanhas.encerrarConcluidas();
        } catch (RuntimeException e) {
            log.warn("Erro ao encerrar campanhas: {}", e.getMessage());
        }
        mailing.depoisDaFila();
    }

    /** De hora em hora, coloca na fila os lembretes de eventos proximos. */
    @Scheduled(cron = "0 5 * * * *", zone = "America/Sao_Paulo")
    public void lembretes() {
        try {
            int n = automaticos.enfileirarLembretes();
            if (n > 0) {
                log.info("{} lembrete(s) de evento colocados na fila", n);
            }
        } catch (RuntimeException e) {
            log.warn("Erro ao gerar lembretes: {}", e.getMessage());
        }
    }
}
