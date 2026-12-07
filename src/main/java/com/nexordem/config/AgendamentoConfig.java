package com.nexordem.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Liga as tarefas agendadas (fila de e-mails, lembretes) e as assincronas (emissao de certificados). */
@Configuration
@EnableScheduling
@EnableAsync
public class AgendamentoConfig {
}
