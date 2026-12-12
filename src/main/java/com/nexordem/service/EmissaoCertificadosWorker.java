package com.nexordem.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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

    private final int paralelo;

    public EmissaoCertificadosWorker(CertificadoService certificados, EmissaoCertificadosRepository emissoes,
            ObjectMapper json, PlatformTransactionManager transacoes,
            @Value("${certificado.emissao.paralelo:3}") int paralelo) {
        this.certificados = certificados;
        this.emissoes = emissoes;
        this.json = json;
        this.tx = new TransactionTemplate(transacoes);
        this.paralelo = Math.max(1, paralelo);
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

    /**
     * Emite os alvos em paralelo (cada um na sua transacao; o Chromium limita as paginas abertas). O progresso e
     * gravado so por esta thread, a cada {@link #PASSO} concluidos.
     */
    void processar(Long id) {
        EmissaoCertificados em = emissoes.findById(id).orElse(null);
        if (em == null || em.getStatus() != StatusEmissao.PROCESSANDO) {
            return;
        }
        int processados = 0;
        int emitidos = 0;
        int falhas = 0;
        List<EmissaoCertificadosDTO.Erro> erros = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(paralelo, Thread.ofPlatform().daemon()
                .name("emissao-certificados-" + id + "-", 1).factory());
        try {
            CompletionService<Resultado> fila = new ExecutorCompletionService<>(pool);
            List<CertificadoService.Alvo> alvos = certificados.lerAlvos(em.getAlvos());
            for (CertificadoService.Alvo alvo : alvos) {
                fila.submit(() -> emitir(em, alvo, id));
            }
            for (int i = 0; i < alvos.size(); i++) {
                Resultado r = fila.take().get();
                if (r.emitido()) {
                    emitidos++;
                }
                if (r.erro() != null) {
                    falhas++;
                    erro(erros, r.alvo(), r.erro());
                }
                processados++;
                if (processados % PASSO == 0) {
                    gravar(id, processados, emitidos, falhas, erros, null);
                }
            }
            gravar(id, processados, emitidos, falhas, erros, StatusEmissao.CONCLUIDA);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            erro(erros, null, "Emissão interrompida.");
            gravar(id, processados, emitidos, falhas, erros, StatusEmissao.FALHA);
        } catch (RuntimeException | ExecutionException ex) {
            log.error("Emissão de certificados {} interrompida", id, ex);
            erro(erros, null, "Emissão interrompida: " + ex.getClass().getSimpleName());
            gravar(id, processados, emitidos, falhas, erros, StatusEmissao.FALHA);
        } finally {
            pool.shutdownNow();
        }
    }

    private record Resultado(CertificadoService.Alvo alvo, boolean emitido, String erro) {
    }

    private Resultado emitir(EmissaoCertificados em, CertificadoService.Alvo alvo, Long id) {
        try {
            boolean ok = certificados.emitirAlvo(em.getEventoId(), alvo, em.isEnviarEmail(), em.getCriadoPor());
            return new Resultado(alvo, ok, null);
        } catch (NegocioException ex) {
            return new Resultado(alvo, false, ex.getMessage());
        } catch (RuntimeException ex) {
            log.error("Falha ao emitir certificado {} na emissão {}", alvo, id, ex);
            return new Resultado(alvo, false, "Erro inesperado ao gerar o certificado.");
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
