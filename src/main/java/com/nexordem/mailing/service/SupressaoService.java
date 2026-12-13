package com.nexordem.mailing.service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.hub.EmpresaDaUnidade;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.SupressaoDTO;
import com.nexordem.mailing.dto.SupressaoRequestDTO;
import com.nexordem.mailing.entidade.SupressaoEmail;
import com.nexordem.mailing.enumerator.MotivoSupressao;
import com.nexordem.mailing.enumerator.StatusContato;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.mailing.repository.SupressaoEmailRepository;
import com.nexordem.service.AuditoriaService;
import com.nexordem.service.DescadastroService;

import lombok.RequiredArgsConstructor;

/**
 * Lista de supressao por unidade: quem esta nela nunca recebe campanhas da unidade. Tambem respeita quem pediu
 * para nao receber comunicados dos eventos (lista global ja existente).
 */
@Service
@RequiredArgsConstructor
public class SupressaoService {

    private static final String ENTIDADE = "SupressaoEmail";

    private final SupressaoEmailRepository repository;
    private final EmpresaDaUnidade empresaDaUnidade;
    private final ContatoRepository contatos;
    private final DescadastroService descadastroEventos;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public Page<SupressaoDTO> listar(Long unidadeId, String termo, Pageable pageable) {
        acesso.exigir(unidadeId);
        return repository.buscar(unidadeId, EmailsMailing.normalizar(termo), pageable).map(SupressaoService::toDto);
    }

    @Transactional
    public SupressaoDTO adicionar(SupressaoRequestDTO dto) {
        acesso.exigir(dto.unidadeId());
        String email = EmailsMailing.normalizar(dto.email());
        if (!EmailsMailing.valido(email)) {
            throw new NegocioException("EMAIL_INVALIDO", "E-mail inválido.");
        }
        if (repository.existsByUnidadeIdAndEmail(dto.unidadeId(), email)) {
            throw new NegocioException("JA_SUPRIMIDO", "Este e-mail já está na lista de supressão.");
        }
        SupressaoEmail s = suprimir(dto.unidadeId(), email,
                dto.motivo() == null ? MotivoSupressao.MANUAL : dto.motivo(), dto.observacao(), acesso.usuarioId());
        SupressaoDTO r = toDto(s);
        auditoria.registrar(ENTIDADE, s.getId(), AcaoAuditoria.CRIACAO, null, r);
        return r;
    }

    /** Remover da supressao: so SUPER_ADMIN e GESTOR. O contato continua com o status que tinha. */
    @Transactional
    public void remover(Long id) {
        SupressaoEmail s = repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("E-mail suprimido", id));
        acesso.exigirGestao(s.getUnidadeId());
        SupressaoDTO antes = toDto(s);
        repository.delete(s);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    /**
     * Grava na supressao (se ainda nao estiver). Em descadastro/bounce/reclamacao, o contato da unidade com esse
     * e-mail muda de status na hora.
     */
    @Transactional
    public SupressaoEmail suprimir(Long unidadeId, String email, MotivoSupressao motivo, String observacao,
            Long usuarioId) {
        String normal = EmailsMailing.normalizar(email);
        SupressaoEmail s = repository.findByUnidadeIdAndEmail(unidadeId, normal).orElseGet(() -> {
            SupressaoEmail n = new SupressaoEmail();
            n.setUnidadeId(unidadeId);
            n.setEmail(normal);
            n.setMotivo(motivo);
            n.setObservacao(observacao == null || observacao.isBlank() ? null : observacao.trim());
            n.setCriadoPor(usuarioId);
            return repository.save(n);
        });
        StatusContato novo = switch (motivo) {
            case DESCADASTRO, RECLAMACAO -> StatusContato.DESCADASTRADO;
            case BOUNCE -> StatusContato.BOUNCE;
            case MANUAL -> null;
        };
        if (novo != null) {
            contatos.findByUnidadeIdAndEmailNormalizado(unidadeId, normal).ifPresent(c -> {
                c.setStatus(novo);
                if (novo == StatusContato.DESCADASTRADO && c.getDescadastradoEm() == null) {
                    c.setDescadastradoEm(LocalDateTime.now());
                }
            });
        }
        return s;
    }

    /** Remove a supressao por descadastro (usado ao reativar com novo consentimento). */
    @Transactional
    public void liberarPorConsentimento(Long unidadeId, String email) {
        repository.findByUnidadeIdAndEmail(unidadeId, EmailsMailing.normalizar(email))
                .filter(s -> s.getMotivo() == MotivoSupressao.DESCADASTRO || s.getMotivo() == MotivoSupressao.MANUAL)
                .ifPresent(repository::delete);
    }

    @Transactional(readOnly = true)
    public boolean suprimido(Long unidadeId, String email) {
        return !suprimidos(unidadeId, Set.of(email)).isEmpty();
    }

    /** Os e-mails (normalizados) que nao podem receber campanhas da unidade. */
    @Transactional(readOnly = true)
    public Set<String> suprimidos(Long unidadeId, Collection<String> emails) {
        Set<String> normais = new HashSet<>();
        emails.forEach(e -> normais.add(EmailsMailing.normalizar(e)));
        Set<String> r = new HashSet<>();
        if (normais.isEmpty()) {
            return r;
        }
        for (var lote : lotes(normais)) {
            r.addAll(repository.suprimidos(unidadeId, lote));
        }
        r.addAll(descadastroEventos.descadastrados(empresaDaUnidade.id(unidadeId), normais));
        return r;
    }

    private static java.util.List<java.util.List<String>> lotes(Set<String> emails) {
        java.util.List<java.util.List<String>> lotes = new java.util.ArrayList<>();
        java.util.List<String> atual = new java.util.ArrayList<>();
        for (String e : emails) {
            atual.add(e);
            if (atual.size() == 1000) {
                lotes.add(atual);
                atual = new java.util.ArrayList<>();
            }
        }
        if (!atual.isEmpty()) {
            lotes.add(atual);
        }
        return lotes;
    }

    static SupressaoDTO toDto(SupressaoEmail s) {
        return new SupressaoDTO(s.getId(), s.getUnidadeId(), s.getEmail(), s.getMotivo(), s.getObservacao(),
                s.getCriadoEm());
    }
}
