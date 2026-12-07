package com.nexordem.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import com.nexordem.dominio.EventosDominio;
import com.nexordem.dto.EmissaoCertificadosDTO;
import com.nexordem.entidade.EmissaoCertificados;
import com.nexordem.enumerator.StatusEmissao;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.repository.EmissaoCertificadosRepository;

import tools.jackson.databind.ObjectMapper;

/**
 * Processa a emissao em lote em segundo plano: cada certificado na sua transacao, com o progresso gravado de
 * tempos em tempos para a tela acompanhar.
 */
@Component
public class EmissaoCertificadosWorker {

    private static final Logger log = LoggerFactory.getLogger(EmissaoCertificadosWorker.class);
    private static final int PASSO = 5;
    private static final int MAX_ERROS = 200;

    private final CertificadoService certificados;
    private final EmissaoCertificadosRepository emissoes;
    private final ObjectMapper json;
    private final TransactionTemplate tx;

    public EmissaoCertificadosWorker(CertificadoService certificados, EmissaoCertificadosRepository emissoes,
            ObjectMapper json, PlatformTransactionManager transacoes) {
        this.certificados = certificados;
        this.emissoes = emissoes;
        this.json = json;
        this.tx = new TransactionTemplate(transacoes);
    }

    /** Emissoes que estavam rodando quando o servidor parou ficam como falha (podem ser refeitas). */
    @EventListener(ApplicationReadyEvent.class)
    public void aoIniciar() {
        Integer n = tx.execute(s -> emissoes.encerrarInterrompidas());
        if (n != null && n > 0) {
            log.warn("{} emissão(ões) de certificados interrompida(s) marcada(s) como falha", n);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoSolicitar(EventosDominio.EmissaoSolicitada e) {
        processar(e.emissaoId());
    }

    void processar(Long id) {
        EmissaoCertificados em = emissoes.findById(id).orElse(null);
        if (em == null || em.getStatus() != StatusEmissao.PROCESSANDO) {
            return;
        }
        int processados = 0;
        int emitidos = 0;
        int falhas = 0;
        List<EmissaoCertificadosDTO.Erro> erros = new ArrayList<>();
        try {
            for (CertificadoService.Alvo alvo : certificados.lerAlvos(em.getAlvos())) {
                try {
                    if (certificados.emitirAlvo(em.getEventoId(), alvo, em.isEnviarEmail(), em.getCriadoPor())) {
                        emitidos++;
                    }
                } catch (NegocioException ex) {
                    falhas++;
                    erro(erros, alvo, ex.getMessage());
                } catch (RuntimeException ex) {
                    falhas++;
                    log.error("Falha ao emitir certificado {} na emissão {}", alvo, id, ex);
                    erro(erros, alvo, "Erro inesperado ao gerar o certificado.");
                }
                processados++;
                if (processados % PASSO == 0) {
                    gravar(id, processados, emitidos, falhas, erros, null);
                }
            }
            gravar(id, processados, emitidos, falhas, erros, StatusEmissao.CONCLUIDA);
        } catch (RuntimeException ex) {
            log.error("Emissão de certificados {} interrompida", id, ex);
            erro(erros, null, "Emissão interrompida: " + ex.getClass().getSimpleName());
            gravar(id, processados, emitidos, falhas, erros, StatusEmissao.FALHA);
        }
    }

    private void erro(List<EmissaoCertificadosDTO.Erro> erros, CertificadoService.Alvo alvo, String mensagem) {
        if (erros.size() < MAX_ERROS) {
            String nome = alvo == null ? "" : certificados.nomeDoAlvo(alvo);
            erros.add(new EmissaoCertificadosDTO.Erro(nome, mensagem));
        }
    }

    private void gravar(Long id, int processados, int emitidos, int falhas, List<EmissaoCertificadosDTO.Erro> erros,
            StatusEmissao fim) {
        tx.executeWithoutResult(s -> {
            EmissaoCertificados em = emissoes.findById(id).orElseThrow();
            em.setProcessados(processados);
            em.setEmitidos(emitidos);
            em.setFalhas(falhas);
            em.setErros(erros.isEmpty() ? null : json.writeValueAsString(erros));
            if (fim != null) {
                em.setStatus(fim);
                em.setConcluidaEm(LocalDateTime.now());
            }
        });
    }
}
