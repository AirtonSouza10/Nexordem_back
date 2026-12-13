package com.nexordem.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.EmailAutomaticoDTO;
import com.nexordem.dto.EmailEventoTemplateDTO;
import com.nexordem.dto.EmailEventoTemplateRequestDTO;
import com.nexordem.dto.EmailsAutomaticosEventoDTO;
import com.nexordem.dto.EnvioTesteEventoDTO;
import com.nexordem.dto.PreviaEmailDTO;
import com.nexordem.dto.PreviaEmailEventoRequestDTO;
import com.nexordem.email.ContextoEmail;
import com.nexordem.email.ResolvedorTemplateEmail;
import com.nexordem.entidade.ConfiguracaoEmailEvento;
import com.nexordem.entidade.EmailMensagem;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.EventoEmailAutomatico;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.ModeloEmail;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.enumerator.OrigemTemplateEmail;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.email.SanitizadorHtmlEmail;
import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.enumerator.CategoriaTemplate;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.enumerator.ModoEdicao;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.mailing.service.EmailsMailing;
import com.nexordem.mailing.service.TemplateService;
import com.nexordem.repository.ConfiguracaoEmailEventoRepository;
import com.nexordem.repository.EventoEmailAutomaticoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.security.UsuarioLogadoUtil;
import com.nexordem.variaveis.ContextoVariaveis;
import com.nexordem.variaveis.VariavelRegistry;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Aba "E-mails automaticos" do evento: liga e desliga cada e-mail, mostra qual template vale (do evento, da
 * unidade, do sistema ou o modelo antigo), personaliza para o evento, volta ao padrao, mostra a previa com uma
 * inscricao real e envia teste.
 */
@Service
@RequiredArgsConstructor
public class EmailsAutomaticosEventoService {

    static final String ENTIDADE = "EmailAutomaticoEvento";
    static final String PREFIXO_TESTE = "[Teste] ";
    static final int MAX_EMAILS_TESTE = 5;

    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final EventoEmailAutomaticoRepository automaticos;
    private final ConfiguracaoEmailEventoRepository configuracoes;
    private final TemplateMailingRepository templates;
    private final TemplateService templateService;
    private final ResolvedorTemplateEmail resolvedor;
    private final ContextoEmail contexto;
    private final InscricaoEventoRepository inscricoes;
    private final VariavelRegistry variaveis;
    private final FilaEmailService fila;
    private final AuditoriaService auditoria;
    private final ObjectMapper json;
    private final com.nexordem.hub.EmpresaDaUnidade empresaDaUnidade;

    @org.springframework.beans.factory.annotation.Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    @Transactional(readOnly = true)
    public EmailsAutomaticosEventoDTO listar(Long eventoId) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(ev);
        Map<FinalidadeEmailEvento, Boolean> ligados = new java.util.EnumMap<>(FinalidadeEmailEvento.class);
        automaticos.findByEventoId(eventoId).forEach(a -> ligados.put(a.getFinalidade(), a.isAtivo()));
        List<EmailAutomaticoDTO> itens = new ArrayList<>();
        for (FinalidadeEmailEvento f : FinalidadeEmailEvento.values()) {
            itens.add(item(ev, f, ligados.getOrDefault(f, true)));
        }
        int dias = configuracoes.findById(eventoId).map(ConfiguracaoEmailEvento::getLembreteDiasAntes).orElse(2);
        return new EmailsAutomaticosEventoDTO(dias, itens);
    }

    @Transactional
    public EmailAutomaticoDTO ativar(Long eventoId, FinalidadeEmailEvento f, boolean ativo) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirGestao(ev);
        if (!f.automatico()) {
            throw new NegocioException("EMAIL_MANUAL", "Este e-mail é enviado pela equipe, não automaticamente.");
        }
        EventoEmailAutomatico a = automaticos.findById(new EventoEmailAutomatico.Chave(eventoId, f))
                .orElseGet(() -> new EventoEmailAutomatico(eventoId, f, true));
        boolean antes = a.isAtivo();
        a.setAtivo(ativo);
        automaticos.saveAndFlush(a);
        auditoria.registrar(ENTIDADE, eventoId, AcaoAuditoria.EDICAO, Map.of("finalidade", f, "ativo", antes),
                Map.of("finalidade", f, "ativo", ativo));
        return item(ev, f, ativo);
    }

    /** Prazo do lembrete (dias antes do inicio). */
    @Transactional
    public void lembrete(Long eventoId, int dias) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirGestao(ev);
        if (dias < 1 || dias > 30) {
            throw new NegocioException("LEMBRETE_INVALIDO", "O lembrete vai de 1 a 30 dias antes do evento.");
        }
        ConfiguracaoEmailEvento c = configuracoes.findById(eventoId).orElseGet(() -> new ConfiguracaoEmailEvento(eventoId));
        c.setLembreteDiasAntes(dias);
        configuracoes.saveAndFlush(c);
    }

    @Transactional(readOnly = true)
    public EmailEventoTemplateDTO template(Long eventoId, FinalidadeEmailEvento f) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(ev);
        return toDTO(personalizado(eventoId, f)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Template personalizado", f.name())));
    }

    /**
     * Copia o template em uso para um template so do evento (se ja existe, devolve o existente). A copia vem do
     * padrao da unidade ou do sistema, ou do modelo antigo, convertido para o editor.
     */
    @Transactional
    public EmailEventoTemplateDTO personalizar(Long eventoId, FinalidadeEmailEvento f) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirGestao(ev);
        Optional<TemplateMailing> existente = personalizado(eventoId, f);
        if (existente.isPresent()) {
            return toDTO(existente.get());
        }
        TemplateMailing t = new TemplateMailing();
        t.setEscopo(EscopoTemplate.EVENTO_TRANSACIONAL);
        t.setFinalidade(f);
        t.setEventoId(eventoId);
        t.setUnidadeId(ev.getUnidade().getId());
        t.setEmpresaId(empresaDaUnidade.id(ev.getUnidade().getId()));
        t.setCategoria(CategoriaTemplate.INSTITUCIONAL);
        t.setModoEdicao(ModoEdicao.LIVRE);
        t.setNome(nome(f, ev));
        Long usuario = UsuarioLogadoUtil.getUsuarioLogado().getId();
        t.setCriadoPor(usuario);
        t.setAtualizadoPor(usuario);
        Optional<ResolvedorTemplateEmail.Resolucao> base = resolvedor.resolver(ev, f);
        if (base.isPresent() && base.get().template() != null) {
            TemplateMailing o = base.get().template();
            t.setAssunto(o.getAssunto());
            t.setPreHeader(o.getPreHeader());
            t.setConteudoJson(o.getConteudoJson());
            t.setMjml(o.getMjml());
            t.setHtmlCompilado(o.getHtmlCompilado());
            t.setThumbnailUrl(o.getThumbnailUrl());
        } else if (base.isPresent()) {
            copiarModelo(t, base.get().modelo());
        } else {
            ResolvedorTemplateEmail.Documento d = ResolvedorTemplateEmail.documentoDoModeloSimples(
                    "<p>Olá, {{participante.primeiroNome}}!</p><p>Escreva aqui a mensagem sobre o evento"
                            + " <strong>{{evento.titulo}}</strong>.</p>");
            t.setAssunto(ResolvedorTemplateEmail.assuntoPadrao(f));
            t.setMjml(d.mjml());
            t.setHtmlCompilado(d.html());
        }
        templates.saveAndFlush(t);
        auditoria.registrar(ENTIDADE, eventoId, AcaoAuditoria.CRIACAO, null,
                Map.of("finalidade", f, "personalizado", t.getId(), "base",
                        base.map(b -> b.origem().name()).orElse("VAZIO")));
        return toDTO(t);
    }

    /** Modelos da finalidade que podem ser a base do e-mail do evento (sistema e unidade). */
    @Transactional(readOnly = true)
    public List<com.nexordem.dto.ModeloEmailEventoDTO> modelos(Long eventoId, FinalidadeEmailEvento f) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(ev);
        return templates.modelosDaFinalidade(ev.getUnidade().getId(), f).stream()
                .map(t -> new com.nexordem.dto.ModeloEmailEventoDTO(t.getId(), t.getNome(), t.getDescricao(),
                        absoluta(t.getThumbnailUrl()), t.isSistema(), t.isPadrao(), t.getAssunto()))
                .toList();
    }

    /**
     * Personaliza a partir de um modelo escolhido na galeria. Se o evento ja tem o personalizado, o conteudo dele
     * vira uma versao e e trocado pelo do modelo.
     */
    @Transactional
    public EmailEventoTemplateDTO usarModelo(Long eventoId, FinalidadeEmailEvento f, Long modeloId) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirGestao(ev);
        TemplateMailing base = templates.findById(modeloId)
                .filter(m -> m.getEscopo() == EscopoTemplate.EVENTO_TRANSACIONAL && m.getFinalidade() == f
                        && m.getEventoId() == null && m.isAtivo()
                        && (m.getUnidadeId() == null ? m.visivelPara(empresaDaUnidade.id(ev.getUnidade().getId()))
                                : m.getUnidadeId().equals(ev.getUnidade().getId())))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Modelo de e-mail", modeloId));
        EmailEventoTemplateDTO atual = personalizar(eventoId, f);
        TemplateMailing t = templates.findById(atual.id()).orElseThrow();
        templateService.guardarVersao(t);
        t.setAssunto(base.getAssunto());
        t.setPreHeader(base.getPreHeader());
        t.setConteudoJson(base.getConteudoJson());
        t.setMjml(base.getMjml());
        t.setHtmlCompilado(base.getHtmlCompilado());
        t.setThumbnailUrl(base.getThumbnailUrl());
        t.setAtualizadoPor(UsuarioLogadoUtil.getUsuarioLogado().getId());
        templates.saveAndFlush(t);
        auditoria.registrar(ENTIDADE, eventoId, AcaoAuditoria.EDICAO, null,
                Map.of("finalidade", f, "personalizado", t.getId(), "modeloBase", modeloId));
        return toDTO(t);
    }

    /** Grava o conteudo do editor no personalizado do evento (o anterior vira uma versao). */
    @Transactional
    public EmailEventoTemplateDTO salvar(Long eventoId, FinalidadeEmailEvento f, EmailEventoTemplateRequestDTO dto) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirGestao(ev);
        TemplateMailing t = personalizado(eventoId, f).orElseThrow(() -> new NegocioException("SEM_PERSONALIZADO",
                "Clique em \"Personalizar para este evento\" antes de editar."));
        if ((dto.conteudoJson() == null || dto.conteudoJson().isNull()) && (dto.mjml() == null || dto.mjml().isBlank())) {
            throw new NegocioException("CONTEUDO_OBRIGATORIO", "O template precisa do conteúdo do editor.");
        }
        variaveis.validar(ContextoVariaveis.EVENTO_INSCRICAO, t.getUnidadeId(), dto.assunto(), dto.preHeader(),
                dto.html());
        String conteudo = dto.conteudoJson() == null || dto.conteudoJson().isNull() ? null
                : json.writeValueAsString(dto.conteudoJson());
        String mjml = conteudo == null ? dto.mjml() : null;
        String html = SanitizadorHtmlEmail.limpar(dto.html());
        if (!java.util.Objects.equals(ler(t.getConteudoJson()), ler(conteudo))
                || !java.util.Objects.equals(t.getMjml(), mjml) || !java.util.Objects.equals(t.getHtmlCompilado(), html)) {
            templateService.guardarVersao(t);
        }
        t.setAssunto(vazio(dto.assunto()));
        t.setPreHeader(vazio(dto.preHeader()));
        t.setConteudoJson(conteudo);
        t.setMjml(mjml);
        t.setHtmlCompilado(html);
        t.setAtualizadoPor(UsuarioLogadoUtil.getUsuarioLogado().getId());
        templates.saveAndFlush(t);
        auditoria.registrar(ENTIDADE, eventoId, AcaoAuditoria.EDICAO, null,
                Map.of("finalidade", f, "personalizado", t.getId(), "versao", t.getVersao()));
        return toDTO(t);
    }

    /** "Voltar ao padrao": arquiva o personalizado; o evento volta a usar o da unidade ou do sistema. */
    @Transactional
    public EmailAutomaticoDTO voltarAoPadrao(Long eventoId, FinalidadeEmailEvento f) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirGestao(ev);
        personalizado(eventoId, f).ifPresent(t -> {
            t.setAtivo(false);
            templates.saveAndFlush(t);
            auditoria.registrar(ENTIDADE, eventoId, AcaoAuditoria.EDICAO, Map.of("personalizado", t.getId()),
                    Map.of("finalidade", f, "voltouAoPadrao", true));
        });
        boolean ligado = automaticos.findById(new EventoEmailAutomatico.Chave(eventoId, f))
                .map(EventoEmailAutomatico::isAtivo).orElse(true);
        return item(ev, f, ligado);
    }

    /** Mostra o e-mail como vai chegar, com uma inscricao do evento ou um participante de exemplo. */
    @Transactional(readOnly = true)
    public PreviaEmailDTO previa(Long eventoId, FinalidadeEmailEvento f, PreviaEmailEventoRequestDTO dto) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(ev);
        InscricaoEvento i = inscricao(ev, dto.codigoInscricao());
        ContextoEmail.Contexto ctx = i == null ? contexto.ficticioDoEvento(ev) : contexto.daInscricao(i, false);
        ResolvedorTemplateEmail.Renderizado r = renderizar(ev, f, dto, ctx);
        String dadosDe = i == null ? "Participante de exemplo" : i.getPessoa().getNomeCompleto() + " · " + i.getCodigo();
        return new PreviaEmailDTO(r.assunto(), r.html(), dadosDe);
    }

    /** Envio de teste (ate 5 enderecos), com o assunto marcado como [Teste]. Nao entra no historico do evento. */
    @Transactional
    public EnvioTesteEventoDTO teste(Long eventoId, FinalidadeEmailEvento f, PreviaEmailEventoRequestDTO dto) {
        Evento ev = eventoService.carregar(eventoId);
        acesso.exigirGestao(ev);
        Set<String> emails = new LinkedHashSet<>();
        List<String> invalidos = new ArrayList<>();
        for (String e : dto.emails() == null ? List.<String>of() : dto.emails()) {
            String n = EmailsMailing.normalizar(e);
            if (n == null || n.isEmpty()) {
                continue;
            }
            if (EmailsMailing.valido(n)) {
                emails.add(n);
            } else {
                invalidos.add(e.trim());
            }
        }
        if (!invalidos.isEmpty()) {
            throw new NegocioException("EMAIL_INVALIDO", "E-mail inválido: " + String.join(", ", invalidos) + ".");
        }
        if (emails.isEmpty()) {
            throw new NegocioException("SEM_DESTINATARIO", "Informe ao menos um e-mail para o teste.");
        }
        if (emails.size() > MAX_EMAILS_TESTE) {
            throw new NegocioException("TESTE_LIMITE", "O teste vai para no máximo " + MAX_EMAILS_TESTE + " e-mails.");
        }
        InscricaoEvento i = inscricao(ev, dto.codigoInscricao());
        ContextoEmail.Contexto ctx = i == null ? contexto.ficticioDoEvento(ev) : contexto.daInscricao(i, true);
        ResolvedorTemplateEmail.Renderizado r = renderizar(ev, f, dto, ctx);
        String assunto = PREFIXO_TESTE + r.assunto();
        if (assunto.length() > 250) {
            assunto = assunto.substring(0, 250);
        }
        List<FilaEmailService.Anexo> anexos = i != null && r.html().contains("cid:" + ContextoEmail.CID_QRCODE)
                ? List.of(new FilaEmailService.Anexo("QRCODE", i.getCodigo()))
                : List.of();
        for (String email : emails) {
            EmailMensagem m = new EmailMensagem();
            m.setFinalidade(f.legado());
            m.setUnidadeId(ev.getUnidade().getId());
            m.setDestinatario(email);
            m.setAssunto(assunto);
            m.setCorpoHtml(r.html());
            fila.enfileirar(m, anexos);
        }
        auditoria.registrar(ENTIDADE, eventoId, AcaoAuditoria.ENVIO, null,
                Map.of("finalidade", f, "teste", List.copyOf(emails)));
        return new EnvioTesteEventoDTO(List.copyOf(emails),
                i == null ? "Participante de exemplo" : i.getPessoa().getNomeCompleto());
    }

    // ------------------------------ apoio ------------------------------

    private ResolvedorTemplateEmail.Renderizado renderizar(Evento ev, FinalidadeEmailEvento f,
            PreviaEmailEventoRequestDTO dto, ContextoEmail.Contexto ctx) {
        if (dto.html() != null && !dto.html().isBlank()) {
            return ResolvedorTemplateEmail.renderizarTemplate(dto.assunto(), dto.preHeader(), dto.html(), f, ctx);
        }
        ResolvedorTemplateEmail.Resolucao r = resolvedor.resolver(ev, f).orElseThrow(() -> new NegocioException(
                "SEM_TEMPLATE", "Não há template para este e-mail. Personalize para este evento para criar um."));
        return resolvedor.renderizar(r, ctx);
    }

    private InscricaoEvento inscricao(Evento ev, String codigo) {
        String c = codigo == null ? "" : codigo.trim().toUpperCase();
        if (c.isEmpty()) {
            return null;
        }
        return inscricoes.findByCodigo(c).filter(i -> i.getEvento().getId().equals(ev.getId()))
                .orElseThrow(() -> new NegocioException("INSCRICAO_NAO_ENCONTRADA",
                        "Nenhuma inscrição com o código " + c + " neste evento."));
    }

    private EmailAutomaticoDTO item(Evento ev, FinalidadeEmailEvento f, boolean ativo) {
        Optional<ResolvedorTemplateEmail.Resolucao> r = resolvedor.resolver(ev, f);
        OrigemTemplateEmail origem = r.map(ResolvedorTemplateEmail.Resolucao::origem).orElse(null);
        java.time.LocalDateTime atualizado = r.map(x -> x.template() != null ? x.template().getAtualizadoEm()
                : x.modelo().getAtualizadoEm()).orElse(null);
        return new EmailAutomaticoDTO(f, f.rotulo(), f.descricao(), f.automatico(), f.automatico() && ativo, origem,
                origem == null ? "Sem template" : origem.rotulo(), r.map(ResolvedorTemplateEmail.Resolucao::id).orElse(null),
                r.map(ResolvedorTemplateEmail.Resolucao::nome).orElse(null),
                r.map(ResolvedorTemplateEmail.Resolucao::assunto).orElse(null), origem == OrigemTemplateEmail.EVENTO,
                atualizado);
    }

    private Optional<TemplateMailing> personalizado(Long eventoId, FinalidadeEmailEvento f) {
        return templates.findFirstByEventoIdAndFinalidadeAndAtivoTrue(eventoId, f);
    }

    /** Modelo antigo para o editor: o visual ja tem o estado do editor; o simples vira um documento MJML. */
    private void copiarModelo(TemplateMailing t, ModeloEmail m) {
        t.setAssunto(m.getAssunto());
        if (m.isVisual() && m.getEditorJson() != null) {
            t.setConteudoJson(m.getEditorJson());
            t.setHtmlCompilado(m.getCorpoHtml());
        } else {
            ResolvedorTemplateEmail.Documento d = ResolvedorTemplateEmail.documentoDoModeloSimples(
                    m.isVisual() ? m.getCorpoSimples() : m.getCorpoHtml());
            t.setMjml(d.mjml());
            t.setHtmlCompilado(m.isVisual() ? m.getCorpoHtml() : d.html());
        }
    }

    private String absoluta(String url) {
        if (url == null || !url.startsWith("/")) {
            return url;
        }
        return (apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl) + url;
    }

    private static String nome(FinalidadeEmailEvento f, Evento ev) {
        String n = f.rotulo() + " · " + ev.getTitulo();
        return n.length() > 120 ? n.substring(0, 120) : n;
    }

    private EmailEventoTemplateDTO toDTO(TemplateMailing t) {
        return new EmailEventoTemplateDTO(t.getId(), t.getEventoId(), t.getUnidadeId(), t.getFinalidade(),
                t.getFinalidade().rotulo(), t.getNome(), t.getAssunto(), t.getPreHeader(), ler(t.getConteudoJson()),
                t.getMjml(), t.getHtmlCompilado(), t.getVersao(), t.getAtualizadoEm());
    }

    private JsonNode ler(String s) {
        return s == null ? null : json.readTree(s);
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
