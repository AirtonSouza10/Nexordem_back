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
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.FormularioMailingDTO;
import com.nexordem.mailing.dto.FormularioPublicoDTO;
import com.nexordem.mailing.dto.InscricaoConfirmadaDTO;
import com.nexordem.mailing.dto.InscricaoListaRequestDTO;
import com.nexordem.mailing.entidade.CategoriaContato;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.entidade.FormularioMailing;
import com.nexordem.mailing.entidade.InscricaoPendenteMailing;
import com.nexordem.mailing.enumerator.BaseLegalLgpd;
import com.nexordem.mailing.enumerator.MotivoSupressao;
import com.nexordem.mailing.enumerator.OrigemContato;
import com.nexordem.mailing.enumerator.StatusContato;
import com.nexordem.mailing.repository.CategoriaContatoRepository;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.mailing.repository.FormularioMailingRepository;
import com.nexordem.mailing.repository.InscricaoPendenteMailingRepository;
import com.nexordem.mailing.repository.SupressaoEmailRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.service.AuditoriaService;
import com.nexordem.service.CaptchaService;
import com.nexordem.service.FilaEmailService;

import lombok.RequiredArgsConstructor;

/**
 * Formulario publico de inscricao na lista (dupla confirmacao): a pessoa preenche, recebe um link por e-mail e so
 * vira contato (origem FORMULARIO, base legal CONSENTIMENTO) depois de clicar. As respostas nao revelam se o e-mail
 * ja estava na lista.
 */
@Service
@RequiredArgsConstructor
public class InscricaoListaService {

    static final String ENTIDADE = "MailingFormulario";
    private static final SecureRandom ALEATORIO = new SecureRandom();
    /** Intervalo minimo entre dois pedidos do mesmo e-mail (evita usar o formulario para lotar a caixa de alguem). */
    static final int MINUTOS_ENTRE_PEDIDOS = 10;
    static final int DIAS_VALIDADE = 7;

    private final com.nexordem.hub.EmpresaDaUnidade empresaDaUnidade;
    private final FormularioMailingRepository formularios;
    private final InscricaoPendenteMailingRepository pendentes;
    private final CategoriaContatoRepository categorias;
    private final ContatoRepository contatos;
    private final SupressaoEmailRepository supressoes;
    private final UnidadeRepository unidades;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;
    private final CaptchaService captcha;
    private final FilaEmailService fila;

    @Value("${api.front.url:http://localhost:4200}")
    private String frontUrl;

    // ---------------------------------------------------------------- configuracao (gestao)

    @Transactional(readOnly = true)
    public FormularioMailingDTO configuracao(Long unidadeId) {
        acesso.exigir(unidadeId);
        return formularios.findById(unidadeId).map(this::dto)
                .orElseGet(() -> new FormularioMailingDTO(unidadeId, false, "Receba nossas novidades por e-mail",
                        "Inscreva-se para receber convites de eventos, cursos e comunicados.", null, false,
                        link(unidadeId)));
    }

    @Transactional
    public FormularioMailingDTO salvar(Long unidadeId, FormularioMailingDTO dto) {
        acesso.exigirGestao(unidadeId);
        unidades.findById(unidadeId).orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId));
        boolean ativo = Boolean.TRUE.equals(dto.ativo());
        if (dto.categoriaPadraoId() != null || ativo) {
            categoriaAtiva(dto.categoriaPadraoId(), unidadeId);
        }
        FormularioMailing f = formularios.findById(unidadeId).orElseGet(() -> {
            FormularioMailing n = new FormularioMailing();
            n.setUnidadeId(unidadeId);
            return n;
        });
        FormularioMailingDTO antes = f.getTitulo() == null ? null : dto(f);
        f.setAtivo(ativo);
        f.setTitulo(dto.titulo().trim());
        f.setTexto(dto.texto() == null || dto.texto().isBlank() ? null : dto.texto().trim());
        f.setCategoriaPadraoId(dto.categoriaPadraoId());
        f.setPermitirEscolher(Boolean.TRUE.equals(dto.permitirEscolher()));
        formularios.saveAndFlush(f);
        auditoria.registrar(ENTIDADE, unidadeId, antes == null ? AcaoAuditoria.CRIACAO : AcaoAuditoria.EDICAO, antes,
                dto(f));
        return dto(f);
    }

    // ---------------------------------------------------------------- publico

    @Transactional(readOnly = true)
    public FormularioPublicoDTO publico(Long unidadeId) {
        FormularioMailing f = ativo(unidadeId);
        List<FormularioPublicoDTO.Categoria> cats = !f.isPermitirEscolher() ? List.of()
                : categorias.findByUnidadeIdOrderByNomeAsc(unidadeId).stream().filter(CategoriaContato::isAtivo)
                        .map(c -> new FormularioPublicoDTO.Categoria(c.getId(), c.getNome(), c.getDescricao()))
                        .toList();
        return new FormularioPublicoDTO(unidadeId, nomeUnidade(unidadeId), f.getTitulo(), f.getTexto(),
                f.getCategoriaPadraoId(), cats, captcha.chaveSite());
    }

    /** Registra o pedido e manda o link de confirmacao. A resposta e a mesma esteja o e-mail na lista ou nao. */
    @Transactional
    public void inscrever(Long unidadeId, InscricaoListaRequestDTO dto, String ip) {
        FormularioMailing f = ativo(unidadeId);
        captcha.verificar(dto.captcha(), ip);
        if (!Boolean.TRUE.equals(dto.consentimento())) {
            throw new NegocioException("CONSENTIMENTO_NECESSARIO",
                    "Marque a autorização para receber os e-mails da unidade.");
        }
        String email = EmailsMailing.normalizar(dto.email());
        if (!EmailsMailing.valido(email)) {
            throw new NegocioException("EMAIL_INVALIDO", "Informe um e-mail válido.");
        }
        Long categoriaId = f.getCategoriaPadraoId();
        if (f.isPermitirEscolher() && dto.categoriaId() != null) {
            categoriaId = categoriaAtiva(dto.categoriaId(), unidadeId).getId();
        }
        if (categoriaId == null) {
            throw new NegocioException("FORMULARIO_INDISPONIVEL", "O formulário ainda não está pronto.");
        }
        if (pendentes.existsByUnidadeIdAndEmailAndCriadoEmAfter(unidadeId, email,
                LocalDateTime.now().minusMinutes(MINUTOS_ENTRE_PEDIDOS))) {
            return; // ja mandamos um link ha pouco: nao repete (e nao conta isso a quem pediu)
        }
        InscricaoPendenteMailing p = new InscricaoPendenteMailing();
        p.setUnidadeId(unidadeId);
        p.setNome(dto.nome().trim());
        p.setEmail(email);
        p.setCategoriaId(categoriaId);
        p.setToken(token());
        p.setIp(ip == null ? null : ip.length() > 64 ? ip.substring(0, 64) : ip);
        pendentes.saveAndFlush(p);
        enviarConfirmacao(p);
    }

    /** Clique no link do e-mail: cria (ou reativa) o contato. Pode ser repetido sem efeito. */
    @Transactional
    public InscricaoConfirmadaDTO confirmar(String token) {
        InscricaoPendenteMailing p = pendentes.findByToken(token == null ? "" : token)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Link de confirmação", token));
        CategoriaContato categoria = categorias.findById(p.getCategoriaId()).orElse(null);
        if (p.getConfirmadoEm() == null) {
            if (p.getCriadoEm().isBefore(LocalDateTime.now().minusDays(DIAS_VALIDADE))) {
                throw new NegocioException("LINK_EXPIRADO",
                        "Este link expirou. Preencha o formulário de novo para receber outro.");
            }
            if (categoria == null || !categoria.isAtivo()) {
                categoria = formularios.findById(p.getUnidadeId()).map(FormularioMailing::getCategoriaPadraoId)
                        .flatMap(categorias::findById).filter(CategoriaContato::isAtivo)
                        .orElseThrow(() -> new NegocioException("FORMULARIO_INDISPONIVEL",
                                "A lista não está mais recebendo inscrições."));
            }
            Contato c = registrarContato(p, categoria);
            p.setConfirmadoEm(LocalDateTime.now());
            com.nexordem.hub.EmpresaDaAcaoPublica.marcar(empresaDaUnidade.id(p.getUnidadeId()));
            auditoria.registrarComo(null, ENTIDADE, p.getUnidadeId(), AcaoAuditoria.APROVACAO, null,
                    Map.of("acao", "inscricao-confirmada", "contatoId", c.getId(), "email", p.getEmail(),
                            "ip", p.getIp() == null ? "" : p.getIp()));
        }
        return new InscricaoConfirmadaDTO(nomeUnidade(p.getUnidadeId()), PublicoMailingService.mascarar(p.getEmail()),
                categoria == null ? null : categoria.getNome());
    }

    private Contato registrarContato(InscricaoPendenteMailing p, CategoriaContato categoria) {
        LocalDateTime agora = LocalDateTime.now();
        Contato c = contatos.findByUnidadeIdAndEmailNormalizado(p.getUnidadeId(), p.getEmail()).orElse(null);
        if (c == null) {
            c = new Contato();
            c.setUnidadeId(p.getUnidadeId());
            c.setNome(p.getNome());
            c.setEmail(p.getEmail());
            c.setEmailNormalizado(p.getEmail());
            c.setOrigem(OrigemContato.FORMULARIO);
        } else if (c.getStatus() == StatusContato.DESCADASTRADO) {
            c.setDescadastradoEm(null);
            c.setMotivoDescadastro(null);
        }
        c.setCategoria(categoria);
        c.setBaseLegalLgpd(BaseLegalLgpd.CONSENTIMENTO);
        c.setConsentimentoEm(agora);
        // o novo consentimento derruba so o descadastro; bounce e bloqueio manual continuam valendo
        var s = supressoes.findByUnidadeIdAndEmail(p.getUnidadeId(), p.getEmail());
        if (s.isPresent() && s.get().getMotivo() == MotivoSupressao.DESCADASTRO) {
            supressoes.delete(s.get());
            s = java.util.Optional.empty();
        }
        if (s.isEmpty() && c.getStatus() != StatusContato.BOUNCE) {
            c.setStatus(StatusContato.ATIVO);
        }
        return contatos.saveAndFlush(c);
    }

    private void enviarConfirmacao(InscricaoPendenteMailing p) {
        String unidade = nomeUnidade(p.getUnidadeId());
        String link = frontUrl + "/m/confirmar-inscricao/" + p.getToken();
        EmailMensagem m = new EmailMensagem();
        m.setFinalidade(FinalidadeEmail.MAILING);
        m.setUnidadeId(p.getUnidadeId());
        m.setDestinatario(p.getEmail());
        m.setNomeDestinatario(p.getNome());
        m.setAssunto("Confirme sua inscrição na lista de " + unidade);
        m.setCorpoHtml("""
                <html><body style="font-family:Arial,sans-serif;color:#0b1f3a;line-height:1.5">
                <p>Olá, %s.</p>
                <p>Recebemos um pedido para incluir este endereço na lista de e-mails de <strong>%s</strong>.
                Para confirmar, use o botão abaixo.</p>
                <p><a href="%s" style="display:inline-block;padding:12px 20px;background:#0f9183;color:#fff;
                border-radius:6px;text-decoration:none">Confirmar inscrição</a></p>
                <p style="color:#5b6b82;font-size:13px">O link vale por %d dias. Se você não fez este pedido,
                ignore este e-mail: sem a confirmação, nada será enviado.</p>
                </body></html>""".formatted(HtmlUtils.htmlEscape(p.getNome()), HtmlUtils.htmlEscape(unidade),
                link, DIAS_VALIDADE));
        fila.enfileirar(m, List.of());
    }

    private FormularioMailing ativo(Long unidadeId) {
        return formularios.findById(unidadeId).filter(FormularioMailing::isAtivo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Formulário de inscrição", unidadeId));
    }

    private CategoriaContato categoriaAtiva(Long categoriaId, Long unidadeId) {
        if (categoriaId == null) {
            throw new NegocioException("CATEGORIA_OBRIGATORIA", "Escolha a categoria de quem se inscreve.");
        }
        return categorias.findById(categoriaId).filter(c -> c.getUnidadeId().equals(unidadeId))
                .filter(CategoriaContato::isAtivo).orElseThrow(() -> new NegocioException("CATEGORIA_INVALIDA",
                        "Escolha uma categoria ativa desta unidade."));
    }

    private String nomeUnidade(Long unidadeId) {
        return unidades.findById(unidadeId).map(u -> u.getNome()).orElse("");
    }

    private String link(Long unidadeId) {
        return frontUrl + "/m/inscricao/" + unidadeId;
    }

    private FormularioMailingDTO dto(FormularioMailing f) {
        return new FormularioMailingDTO(f.getUnidadeId(), f.isAtivo(), f.getTitulo(), f.getTexto(),
                f.getCategoriaPadraoId(), f.isPermitirEscolher(), link(f.getUnidadeId()));
    }

    private static String token() {
        byte[] b = new byte[32];
        ALEATORIO.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
