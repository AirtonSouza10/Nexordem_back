package com.nexordem.mailing.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import com.nexordem.entidade.EmailMensagem;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.RemetenteDTO;
import com.nexordem.mailing.dto.RemetenteRequestDTO;
import com.nexordem.mailing.entidade.RemetenteMailing;
import com.nexordem.mailing.repository.RemetenteMailingRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.service.AuditoriaService;
import com.nexordem.service.FilaEmailService;

import lombok.RequiredArgsConstructor;

/**
 * Remetentes verificados: o administrador cadastra o endereco e o sistema manda um link para ele; so depois de
 * confirmado o endereco aparece como remetente das campanhas da unidade. O dominio precisa ter SPF/DKIM
 * autorizando o servidor SMTP (ver docs/mailing.md).
 */
@Service
@RequiredArgsConstructor
public class RemetenteService {

    static final String ENTIDADE = "MailingRemetente";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final com.nexordem.hub.EmpresaDaUnidade empresaDaUnidade;
    private final RemetenteMailingRepository repository;
    private final UnidadeRepository unidades;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;
    private final FilaEmailService fila;

    @Value("${api.front.url:http://localhost:4200}")
    private String frontUrl;

    @Transactional(readOnly = true)
    public List<RemetenteDTO> listar(Long unidadeId) {
        acesso.exigir(unidadeId);
        return repository.findByUnidadeIdOrderByNomeAsc(unidadeId).stream().map(RemetenteService::dto).toList();
    }

    @Transactional
    public RemetenteDTO criar(RemetenteRequestDTO dto) {
        exigirAdmin();
        unidades.findById(dto.unidadeId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", dto.unidadeId()));
        String email = EmailsMailing.normalizar(dto.email());
        if (!EmailsMailing.valido(email)) {
            throw new NegocioException("EMAIL_INVALIDO", "E-mail inválido.");
        }
        if (repository.findByUnidadeIdAndEmail(dto.unidadeId(), email).isPresent()) {
            throw new NegocioException("REMETENTE_DUPLICADO", "Este endereço já é remetente da unidade.");
        }
        RemetenteMailing r = new RemetenteMailing();
        r.setUnidadeId(dto.unidadeId());
        r.setNome(dto.nome().trim());
        r.setEmail(email);
        r.setCriadoPor(acesso.usuarioId());
        repository.saveAndFlush(r);
        enviarVerificacao(r);
        auditoria.registrar(ENTIDADE, r.getId(), AcaoAuditoria.CRIACAO, null, dto(r));
        return dto(r);
    }

    @Transactional
    public RemetenteDTO atualizarNome(Long id, String nome) {
        exigirAdmin();
        RemetenteMailing r = carregar(id);
        if (nome == null || nome.isBlank() || nome.length() > 120) {
            throw new NegocioException("NOME_INVALIDO", "Informe o nome (até 120 caracteres).");
        }
        RemetenteDTO antes = dto(r);
        r.setNome(nome.trim());
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, dto(r));
        return dto(r);
    }

    @Transactional
    public RemetenteDTO reenviarVerificacao(Long id) {
        exigirAdmin();
        RemetenteMailing r = carregar(id);
        if (r.isVerificado()) {
            throw new NegocioException("REMETENTE_VERIFICADO", "Este remetente já foi confirmado.");
        }
        enviarVerificacao(r);
        return dto(r);
    }

    @Transactional
    public void excluir(Long id) {
        exigirAdmin();
        RemetenteMailing r = carregar(id);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, dto(r), null);
        repository.delete(r);
    }

    /** Link publico do e-mail de verificacao. */
    @Transactional
    public RemetenteDTO confirmar(String token) {
        RemetenteMailing r = repository.findByTokenVerificacao(token == null ? "" : token)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Link de verificação", token));
        if (!r.isVerificado()) {
            r.setVerificado(true);
            r.setVerificadoEm(LocalDateTime.now());
            com.nexordem.hub.EmpresaDaAcaoPublica.marcar(empresaDaUnidade.id(r.getUnidadeId()));
            auditoria.registrarComo(null, ENTIDADE, r.getId(), AcaoAuditoria.APROVACAO, null,
                    Map.of("acao", "verificado-pelo-link", "email", r.getEmail()));
        }
        return dto(r);
    }

    /** O endereco pode ser usado como remetente das campanhas da unidade. */
    @Transactional(readOnly = true)
    public boolean verificado(Long unidadeId, String email) {
        return email != null && repository.existsByUnidadeIdAndEmailAndVerificadoTrue(unidadeId,
                EmailsMailing.normalizar(email));
    }

    private void enviarVerificacao(RemetenteMailing r) {
        byte[] b = new byte[32];
        ALEATORIO.nextBytes(b);
        r.setTokenVerificacao(Base64.getUrlEncoder().withoutPadding().encodeToString(b));
        r.setVerificacaoEnviadaEm(LocalDateTime.now());
        String unidade = unidades.findById(r.getUnidadeId()).map(u -> u.getNome()).orElse("");
        String link = frontUrl + "/m/remetente/" + r.getTokenVerificacao();
        EmailMensagem m = new EmailMensagem();
        m.setFinalidade(FinalidadeEmail.MAILING);
        m.setUnidadeId(r.getUnidadeId());
        m.setDestinatario(r.getEmail());
        m.setNomeDestinatario(r.getNome());
        m.setAssunto("Confirme o remetente das campanhas de " + unidade);
        m.setCorpoHtml("""
                <html><body style="font-family:Arial,sans-serif;color:#0b1f3a;line-height:1.5">
                <p>Olá,</p>
                <p>Este endereço foi cadastrado como remetente das campanhas de e-mail de <strong>%s</strong>
                no Nexordem. Para autorizar, confirme pelo botão abaixo.</p>
                <p><a href="%s" style="display:inline-block;padding:12px 20px;background:#0f9183;color:#fff;
                border-radius:6px;text-decoration:none">Confirmar remetente</a></p>
                <p style="color:#5b6b82;font-size:13px">Se você não reconhece este pedido, ignore este e-mail:
                nada será enviado em seu nome.</p>
                </body></html>""".formatted(HtmlUtils.htmlEscape(unidade), link));
        fila.enfileirar(m, List.of());
    }

    private RemetenteMailing carregar(Long id) {
        return repository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Remetente", id));
    }

    private void exigirAdmin() {
        if (!acesso.isSuperAdmin()) {
            throw new AcessoNegadoException("Só o administrador cadastra remetentes.");
        }
    }

    static RemetenteDTO dto(RemetenteMailing r) {
        return new RemetenteDTO(r.getId(), r.getUnidadeId(), r.getNome(), r.getEmail(), r.isVerificado(),
                r.getVerificadoEm(), r.getVerificacaoEnviadaEm());
    }
}
