package com.nexordem.mailing.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.mailing.dto.ConfiguracaoMailingDTO;
import com.nexordem.mailing.entidade.ConfiguracaoMailing;
import com.nexordem.mailing.repository.ConfiguracaoMailingRepository;
import com.nexordem.service.AuditoriaService;

import lombok.RequiredArgsConstructor;

/** Limites de envio das campanhas por unidade (sem configuracao, valem os padroes do sistema). */
@Service
@RequiredArgsConstructor
public class ConfiguracaoMailingService {

    private final ConfiguracaoMailingRepository repository;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;

    @Value("${api.mailing.limite-por-minuto:30}")
    private int padraoPorMinuto;

    @Value("${api.mailing.limite-por-hora:600}")
    private int padraoPorHora;

    @Transactional(readOnly = true)
    public ConfiguracaoMailingDTO buscar(Long unidadeId) {
        acesso.exigir(unidadeId);
        return limites(unidadeId);
    }

    /** Sem checar acesso (uso interno do disparo). */
    public ConfiguracaoMailingDTO limites(Long unidadeId) {
        return repository.findById(unidadeId)
                .map(c -> new ConfiguracaoMailingDTO(unidadeId, c.getLimitePorMinuto(), c.getLimitePorHora(),
                        c.isPermitirTrocaCategoria(), false))
                .orElseGet(() -> new ConfiguracaoMailingDTO(unidadeId, padraoPorMinuto, padraoPorHora, false, true));
    }

    @Transactional
    public ConfiguracaoMailingDTO salvar(Long unidadeId, ConfiguracaoMailingDTO dto) {
        acesso.exigirGestao(unidadeId);
        ConfiguracaoMailingDTO antes = limites(unidadeId);
        ConfiguracaoMailing c = repository.findById(unidadeId).orElseGet(() -> {
            ConfiguracaoMailing n = new ConfiguracaoMailing();
            n.setUnidadeId(unidadeId);
            return n;
        });
        c.setLimitePorMinuto(dto.limitePorMinuto());
        c.setLimitePorHora(Math.max(dto.limitePorHora(), dto.limitePorMinuto()));
        c.setPermitirTrocaCategoria(dto.trocaCategoriaPermitida());
        repository.save(c);
        ConfiguracaoMailingDTO depois = limites(unidadeId);
        auditoria.registrar("MailingConfiguracao", unidadeId, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }
}
