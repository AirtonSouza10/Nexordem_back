package com.nexordem.service;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.ConfiguracaoEmailEventoDTO;
import com.nexordem.dto.EmailMensagemDTO;
import com.nexordem.entidade.ConfiguracaoEmailEvento;
import com.nexordem.entidade.EmailMensagem;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.StatusEmail;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.ConfiguracaoEmailEventoRepository;
import com.nexordem.repository.EmailMensagemRepository;
import com.nexordem.security.EventoAcessoService;

import lombok.RequiredArgsConstructor;

/** E-mails de um evento: quais automaticos estao ligados e o historico de envios. */
@Service
@RequiredArgsConstructor
public class EmailEventoService {

    private static final String ENTIDADE = "ConfiguracaoEmailEvento";

    private final ConfiguracaoEmailEventoRepository configuracoes;
    private final EmailMensagemRepository mensagens;
    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final AuditoriaService auditoria;
    private final FilaEmailService fila;

    @Transactional(readOnly = true)
    public ConfiguracaoEmailEventoDTO configuracao(Long eventoId) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        return toDTO(configuracoes.findById(eventoId).orElseGet(() -> new ConfiguracaoEmailEvento(eventoId)));
    }

    @Transactional
    public ConfiguracaoEmailEventoDTO salvar(Long eventoId, ConfiguracaoEmailEventoDTO dto) {
        acesso.exigirGestao(eventoService.carregar(eventoId));
        ConfiguracaoEmailEvento c = configuracoes.findById(eventoId)
                .orElseGet(() -> new ConfiguracaoEmailEvento(eventoId));
        ConfiguracaoEmailEventoDTO antes = toDTO(c);
        c.setInscricaoRecebida(dto.inscricaoRecebida());
        c.setConfirmacao(dto.confirmacao());
        c.setPagamentoConfirmado(dto.pagamentoConfirmado());
        c.setVagaLiberada(dto.vagaLiberada());
        c.setCancelamento(dto.cancelamento());
        c.setLembrete(dto.lembrete());
        c.setLembreteDiasAntes(dto.lembreteDiasAntes());
        configuracoes.saveAndFlush(c);
        ConfiguracaoEmailEventoDTO depois = toDTO(c);
        auditoria.registrar(ENTIDADE, eventoId, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional(readOnly = true)
    public Page<EmailMensagemDTO> listar(Long eventoId, StatusEmail status, Pageable pageable) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        return mensagens.doEvento(eventoId, status, pageable).map(EmailEventoService::toDTO);
    }

    @Transactional(readOnly = true)
    public Map<StatusEmail, Long> resumo(Long eventoId) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        Map<StatusEmail, Long> r = new LinkedHashMap<>();
        for (StatusEmail s : StatusEmail.values()) {
            r.put(s, 0L);
        }
        for (Object[] linha : mensagens.contarPorStatus(eventoId)) {
            r.put((StatusEmail) linha[0], (Long) linha[1]);
        }
        return r;
    }

    /** Corpo do e-mail como foi enviado (para conferir). */
    @Transactional(readOnly = true)
    public String corpo(Long eventoId, Long id) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        return carregar(eventoId, id).getCorpoHtml().replace(com.nexordem.email.TemplateEmail.LINK_DESCADASTRO, "#");
    }

    @Transactional
    public EmailMensagemDTO reenviar(Long eventoId, Long id) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        EmailMensagem m = carregar(eventoId, id);
        fila.reenviar(m);
        auditoria.registrar("EmailMensagem", m.getId(), AcaoAuditoria.ENVIO, null,
                java.util.Map.of("acao", "reenvio", "para", m.getDestinatario()));
        return toDTO(m);
    }

    @Transactional
    public int reenviarFalhas(Long eventoId) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        var falhas = mensagens.findByEventoIdAndStatus(eventoId, StatusEmail.FALHA);
        falhas.forEach(fila::reenviar);
        if (!falhas.isEmpty()) {
            auditoria.registrar("EmailMensagem", eventoId, AcaoAuditoria.ENVIO, null,
                    java.util.Map.of("acao", "reenvio-falhas", "quantidade", falhas.size()));
        }
        return falhas.size();
    }

    private EmailMensagem carregar(Long eventoId, Long id) {
        return mensagens.findById(id).filter(m -> eventoId.equals(m.getEventoId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("E-mail", id));
    }

    private static ConfiguracaoEmailEventoDTO toDTO(ConfiguracaoEmailEvento c) {
        return new ConfiguracaoEmailEventoDTO(c.isInscricaoRecebida(), c.isConfirmacao(), c.isPagamentoConfirmado(),
                c.isVagaLiberada(), c.isCancelamento(), c.isLembrete(), c.getLembreteDiasAntes());
    }

    static EmailMensagemDTO toDTO(EmailMensagem m) {
        return new EmailMensagemDTO(m.getId(), m.getInscricaoId(), m.getFinalidade(), m.getDestinatario(),
                m.getNomeDestinatario(), m.getAssunto(), m.getStatus(), m.getTentativas(), m.getErro(),
                m.getEnviadoEm(), m.getCriadoEm());
    }
}
