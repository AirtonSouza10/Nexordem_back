package com.nexordem.mailing.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.AgendarCampanhaDTO;
import com.nexordem.mailing.dto.CampanhaDTO;
import com.nexordem.mailing.dto.CampanhaEnvioDTO;
import com.nexordem.mailing.dto.CampanhaRequestDTO;
import com.nexordem.mailing.dto.CampanhaResumoDTO;
import com.nexordem.mailing.dto.ChecagemEmailDTO;
import com.nexordem.mailing.dto.ContagemDestinatariosDTO;
import com.nexordem.mailing.dto.ConteudoCampanhaDTO;
import com.nexordem.mailing.dto.DestinatariosRequestDTO;
import com.nexordem.mailing.dto.VerificacaoEmailDTO;
import com.nexordem.mailing.email.ChecagensEmail;
import com.nexordem.mailing.email.ContextoMailing;
import com.nexordem.mailing.email.SanitizadorHtmlEmail;
import com.nexordem.mailing.entidade.CampanhaEnvio;
import com.nexordem.mailing.entidade.CampanhaMailing;
import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.enumerator.StatusCampanha;
import com.nexordem.mailing.enumerator.StatusEnvioCampanha;
import com.nexordem.mailing.enumerator.TipoDestinatario;
import com.nexordem.mailing.repository.CampanhaEnvioRepository;
import com.nexordem.mailing.repository.CampanhaMailingRepository;
import com.nexordem.mailing.repository.CategoriaContatoRepository;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.service.AuditoriaService;
import com.nexordem.service.ExportacaoService;
import com.nexordem.utils.PlanilhaXlsx;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Campanhas do mailing: rascunho → (agendada) → envio → concluida. Configuracao, destinatarios e conteudo podem
 * mudar ate o disparo; depois, so pausar, retomar ou cancelar.
 */
@Service
@RequiredArgsConstructor
public class CampanhaMailingService {

    static final String ENTIDADE = "MailingCampanha";
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final com.nexordem.hub.EmpresaDaUnidade empresaDaUnidade;
    private final CampanhaMailingRepository repository;
    private final CampanhaEnvioRepository envios;
    private final CategoriaContatoRepository categorias;
    private final ContatoRepository contatos;
    private final TemplateMailingRepository templates;
    private final UnidadeRepository unidades;
    private final DestinatariosCampanha destinatarios;
    private final DisparoCampanhaService disparo;
    private final RemetenteService remetentes;
    private final ContextoMailing contexto;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;
    private final ObjectMapper json;

    // ------------------------------------------------------------------ consulta

    @Transactional(readOnly = true)
    public Page<CampanhaResumoDTO> listar(Long unidadeId, StatusCampanha status, String termo, Pageable pageable) {
        acesso.exigir(unidadeId);
        String t = termo == null ? "" : termo.trim().toLowerCase();
        return repository.buscar(unidadeId, status, t, pageable).map(CampanhaMailingService::resumo);
    }

    @Transactional(readOnly = true)
    public CampanhaDTO buscar(Long id) {
        return toDTO(carregar(id));
    }

    @Transactional(readOnly = true)
    public ContagemDestinatariosDTO contar(DestinatariosRequestDTO dto) {
        acesso.exigir(dto.unidadeId());
        return DestinatariosCampanha.contar(destinatarios.resolver(dto));
    }

    @Transactional(readOnly = true)
    public Page<CampanhaEnvioDTO> destinatarios(Long id, StatusEnvioCampanha status, String termo, String interacao,
            Pageable pageable) {
        CampanhaMailing c = carregar(id);
        return envios.buscar(c.getId(), status, termo(termo), interacao(interacao), pageable)
                .map(CampanhaMailingService::envioDTO);
    }

    /** Destinatarios com o filtro da tela, em planilha (ate 50 mil linhas). */
    @Transactional(readOnly = true)
    public ExportacaoService.Arquivo exportarDestinatarios(Long id, StatusEnvioCampanha status, String termo,
            String interacao) {
        CampanhaMailing c = carregar(id);
        List<CampanhaEnvio> lista = envios.buscar(c.getId(), status, termo(termo), interacao(interacao),
                PageRequest.of(0, 50_000, Sort.by("id")))
                .getContent();
        List<String> colunas = List.of("Nome", "E-mail", "Situação", "Enviado em", "Aberto em", "Aberturas",
                "Clicado em", "Cliques", "Descadastrou em", "Bounce em", "Detalhe");
        List<List<Object>> linhas = new ArrayList<>();
        for (CampanhaEnvio e : lista) {
            linhas.add(Arrays.asList(e.getNome() == null ? "" : e.getNome(), e.getEmail(),
                    e.getStatus().name(), vazio(e.getEnviadoEm()), vazio(e.getAbertoEm()), e.getTotalAberturas(),
                    vazio(e.getClicadoEm()), e.getTotalCliques(), vazio(e.getDescadastradoEm()),
                    vazio(e.getBounceEm()), e.getErro() == null ? "" : e.getErro()));
        }
        try (PlanilhaXlsx p = new PlanilhaXlsx()) {
            p.aba("Destinatários", colunas, linhas, null);
            return new ExportacaoService.Arquivo("campanha-" + c.getId() + "-destinatarios.xlsx", p.bytes());
        }
    }

    private static Object vazio(Object o) {
        return o == null ? "" : o;
    }

    private static String termo(String termo) {
        return termo == null ? "" : termo.trim().toLowerCase();
    }

    private static String interacao(String interacao) {
        return interacao == null ? "" : interacao.trim().toUpperCase();
    }

    /** Checagens do conteudo (as do editor) e da campanha: sem destinatarios ou sem conteudo nao envia. */
    @Transactional(readOnly = true)
    public VerificacaoEmailDTO verificar(Long id) {
        return verificar(carregar(id));
    }

    private VerificacaoEmailDTO verificar(CampanhaMailing c) {
        List<ChecagemEmailDTO> itens = new ArrayList<>();
        VerificacaoEmailDTO v = null;
        if (c.getHtmlCompilado() == null || c.getHtmlCompilado().isBlank()) {
            itens.add(new ChecagemEmailDTO(ChecagemEmailDTO.Nivel.ERRO, "SEM_CONTEUDO",
                    "A campanha ainda não tem conteúdo. Abra o editor e salve o e-mail.", List.of()));
        } else {
            v = ChecagensEmail.verificar(c.getAssunto(), SanitizadorHtmlEmail.limpar(c.getHtmlCompilado()),
                    contexto.conhecidas(c.getUnidadeId()));
            itens.addAll(v.itens());
        }
        if (v == null && (c.getAssunto() == null || c.getAssunto().isBlank())) {
            itens.add(new ChecagemEmailDTO(ChecagemEmailDTO.Nivel.ERRO, "ASSUNTO_VAZIO", "Preencha o assunto.",
                    List.of()));
        }
        if (c.getRemetenteEmail() != null && !remetentes.verificado(c.getUnidadeId(), c.getRemetenteEmail())) {
            itens.add(new ChecagemEmailDTO(ChecagemEmailDTO.Nivel.ERRO, "REMETENTE_NAO_VERIFICADO",
                    "O remetente " + c.getRemetenteEmail() + " não está mais confirmado. Escolha outro.", List.of()));
        }
        if (DestinatariosCampanha.contar(destinatarios.resolver(DisparoCampanhaService.destinatariosDe(c)))
                .total() == 0) {
            itens.add(new ChecagemEmailDTO(ChecagemEmailDTO.Nivel.ERRO, "SEM_DESTINATARIOS",
                    "Nenhum destinatário vai receber a campanha. Revise os destinatários.", List.of()));
        }
        boolean pode = itens.stream().noneMatch(i -> i.nivel() == ChecagemEmailDTO.Nivel.ERRO);
        return new VerificacaoEmailDTO(pode, itens, v == null ? 0 : v.tamanhoBytes(),
                v == null ? null : v.textoPlano());
    }

    // ------------------------------------------------------------------ edicao

    @Transactional
    public CampanhaDTO criar(CampanhaRequestDTO dto) {
        acesso.exigir(dto.unidadeId());
        CampanhaMailing c = new CampanhaMailing();
        c.setUnidadeId(dto.unidadeId());
        c.setCriadoPor(acesso.usuarioId());
        preencher(c, dto);
        if (c.getRemetenteNome() == null) {
            c.setRemetenteNome(nomeUnidade(dto.unidadeId()));
        }
        if (dto.templateOrigemId() != null) {
            copiarTemplate(c, dto.templateOrigemId());
        }
        repository.saveAndFlush(c);
        auditoria.registrar(ENTIDADE, c.getId(), AcaoAuditoria.CRIACAO, null, auditavel(c));
        return toDTO(c);
    }

    /** Conteudo montado pelo sistema (ex.: convite preenchido com os dados do evento), ainda em MJML. */
    @Transactional
    CampanhaDTO conteudoGerado(Long id, String mjml, String html) {
        CampanhaMailing c = editavel(id);
        c.setConteudoJson(null);
        c.setMjml(mjml);
        c.setHtmlCompilado(html);
        repository.saveAndFlush(c);
        return toDTO(c);
    }

    /** Cria um rascunho a partir de um template da galeria ("Usar"). */
    @Transactional
    public CampanhaDTO criarDeTemplate(Long templateId, Long unidadeId) {
        acesso.exigir(unidadeId);
        TemplateMailing t = templateVisivel(templateId, unidadeId);
        String nome = t.getNome() + " · " + LocalDateTime.now().format(DATA);
        return criar(new CampanhaRequestDTO(unidadeId, nome.length() > 150 ? nome.substring(0, 150) : nome,
                null, null, null, null, null, TipoDestinatario.CATEGORIAS, List.of(), List.of(), null, null, false, false,
                templateId));
    }

    @Transactional
    public CampanhaDTO atualizar(Long id, CampanhaRequestDTO dto) {
        CampanhaMailing c = editavel(id);
        if (!c.getUnidadeId().equals(dto.unidadeId())) {
            throw new NegocioException("CAMPANHA_UNIDADE", "A campanha não pode mudar de unidade.");
        }
        Map<String, Object> antes = auditavel(c);
        preencher(c, dto);
        c.setAtualizadoPor(acesso.usuarioId());
        repository.saveAndFlush(c);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, auditavel(c));
        return toDTO(c);
    }

    @Transactional
    public CampanhaDTO salvarConteudo(Long id, ConteudoCampanhaDTO dto) {
        CampanhaMailing c = editavel(id);
        if (dto.html().length() > SanitizadorHtmlEmail.TAMANHO_MAXIMO) {
            throw new NegocioException("HTML_GRANDE", "O e-mail passou do tamanho máximo.");
        }
        c.setConteudoJson(dto.conteudoJson() == null || dto.conteudoJson().isNull() ? null
                : json.writeValueAsString(dto.conteudoJson()));
        if (c.getConteudoJson() != null) {
            c.setMjml(null);
        }
        c.setHtmlCompilado(dto.html());
        if (dto.assunto() != null) {
            c.setAssunto(vazioNulo(dto.assunto()));
        }
        if (dto.preHeader() != null) {
            c.setPreHeader(vazioNulo(dto.preHeader()));
        }
        c.setAtualizadoPor(acesso.usuarioId());
        repository.saveAndFlush(c);
        return toDTO(c);
    }

    @Transactional
    public void excluir(Long id) {
        CampanhaMailing c = carregar(id);
        boolean podeExcluir = c.getStatus() == StatusCampanha.RASCUNHO
                || (c.getStatus() == StatusCampanha.CANCELADA && c.getIniciadaEm() == null);
        if (!podeExcluir) {
            throw new NegocioException("CAMPANHA_STATUS",
                    "Só rascunhos (ou campanhas canceladas antes do envio) podem ser excluídos.");
        }
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, auditavel(c), null);
        repository.delete(c);
    }

    @Transactional
    public CampanhaDTO duplicar(Long id) {
        CampanhaMailing o = carregar(id);
        CampanhaMailing c = copiar(o, "Cópia de " + o.getNome());
        c.setTipoDestinatario(o.getTipoDestinatario());
        c.setCategoriaIds(new LinkedHashSet<>(o.getCategoriaIds()));
        c.setContatoIds(new LinkedHashSet<>(o.getContatoIds()));
        c.setEmailAvulso(o.getEmailAvulso());
        c.setNomeAvulso(o.getNomeAvulso());
        repository.saveAndFlush(c);
        auditoria.registrar(ENTIDADE, c.getId(), AcaoAuditoria.CRIACAO, null,
                Map.of("duplicadaDe", id, "nome", c.getNome()));
        return toDTO(c);
    }

    /**
     * Novo rascunho com o mesmo conteudo, so para quem recebeu e nao abriu (nem clicou, saiu da lista ou voltou
     * com bounce). Exige a campanha concluida e com rastreamento de aberturas; o assunto pode ser trocado antes.
     */
    @Transactional
    public CampanhaDTO reenviarNaoAbriram(Long id) {
        CampanhaMailing o = carregar(id);
        if (o.getStatus() != StatusCampanha.CONCLUIDA && o.getStatus() != StatusCampanha.CONCLUIDA_COM_FALHAS) {
            throw new NegocioException("CAMPANHA_NAO_CONCLUIDA", "Espere o envio terminar para reenviar.");
        }
        if (!o.isRastrearAberturas()) {
            throw new NegocioException("SEM_RASTREIO_ABERTURAS",
                    "Esta campanha não registrou aberturas, então não dá para saber quem não abriu.");
        }
        List<Long> ids = envios.naoAbriram(id);
        if (ids.isEmpty()) {
            throw new NegocioException("TODOS_ABRIRAM", "Todos os destinatários já abriram esta campanha.");
        }
        if (ids.size() > DestinatariosCampanha.MAX_CONTATOS_ESCOLHIDOS) {
            throw new NegocioException("CONTATOS_DEMAIS", "Mais de " + DestinatariosCampanha.MAX_CONTATOS_ESCOLHIDOS
                    + " destinatários não abriram: use uma categoria para o reenvio.");
        }
        CampanhaMailing c = copiar(o, "Reenvio: " + o.getNome());
        c.setTipoDestinatario(TipoDestinatario.CONTATOS);
        c.setContatoIds(new LinkedHashSet<>(ids));
        repository.saveAndFlush(c);
        auditoria.registrar(ENTIDADE, c.getId(), AcaoAuditoria.CRIACAO, null,
                Map.of("reenvioDe", id, "nome", c.getNome(), "contatos", ids.size()));
        return toDTO(c);
    }

    private CampanhaMailing copiar(CampanhaMailing o, String nome) {
        CampanhaMailing c = new CampanhaMailing();
        c.setUnidadeId(o.getUnidadeId());
        c.setNome(nome.length() > 150 ? nome.substring(0, 150) : nome);
        c.setAssunto(o.getAssunto());
        c.setPreHeader(o.getPreHeader());
        c.setRemetenteNome(o.getRemetenteNome());
        c.setRemetenteEmail(o.getRemetenteEmail());
        c.setResponderPara(o.getResponderPara());
        c.setTemplateOrigemId(o.getTemplateOrigemId());
        c.setConteudoJson(o.getConteudoJson());
        c.setMjml(o.getMjml());
        c.setHtmlCompilado(o.getHtmlCompilado());
        c.setRastrearAberturas(o.isRastrearAberturas());
        c.setRastrearCliques(o.isRastrearCliques());
        c.setCriadoPor(acesso.usuarioId());
        return c;
    }

    // ------------------------------------------------------------------ envio

    @Transactional
    public CampanhaDTO enviarAgora(Long id) {
        CampanhaMailing c = travarEditavel(id);
        exigirPronta(c);
        c.setAgendadaPara(null);
        disparo.congelar(c);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.ENVIO, null,
                Map.of("acao", "enviar-agora", "destinatarios", c.getTotalDestinatarios()));
        return toDTO(c);
    }

    @Transactional
    public CampanhaDTO agendar(Long id, AgendarCampanhaDTO dto) {
        CampanhaMailing c = travarEditavel(id);
        if (!dto.agendadaPara().isAfter(LocalDateTime.now().plusMinutes(1))) {
            throw new NegocioException("AGENDAMENTO_PASSADO",
                    "Escolha um horário no futuro (horário de Brasília).");
        }
        exigirPronta(c);
        c.setAgendadaPara(dto.agendadaPara().withSecond(0).withNano(0));
        c.setStatus(StatusCampanha.AGENDADA);
        c.setAtualizadoPor(acesso.usuarioId());
        repository.saveAndFlush(c);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.ENVIO, null,
                Map.of("acao", "agendar", "agendadaPara", c.getAgendadaPara().toString()));
        return toDTO(c);
    }

    /** Volta a campanha agendada para rascunho. */
    @Transactional
    public CampanhaDTO desagendar(Long id) {
        CampanhaMailing c = travar(id);
        if (c.getStatus() != StatusCampanha.AGENDADA) {
            throw new NegocioException("CAMPANHA_STATUS", "A campanha não está agendada.");
        }
        c.setStatus(StatusCampanha.RASCUNHO);
        c.setAgendadaPara(null);
        repository.saveAndFlush(c);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, null, Map.of("acao", "desagendar"));
        return toDTO(c);
    }

    @Transactional
    public CampanhaDTO pausar(Long id) {
        CampanhaMailing c = travar(id);
        disparo.pausar(c);
        repository.saveAndFlush(c);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.ENVIO, null, Map.of("acao", "pausar"));
        return toDTO(c);
    }

    @Transactional
    public CampanhaDTO retomar(Long id) {
        CampanhaMailing c = travar(id);
        disparo.retomar(c);
        repository.saveAndFlush(c);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.ENVIO, null, Map.of("acao", "retomar"));
        return toDTO(c);
    }

    @Transactional
    public CampanhaDTO cancelar(Long id) {
        CampanhaMailing c = travar(id);
        disparo.cancelar(c);
        repository.saveAndFlush(c);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.ENVIO, null, Map.of("acao", "cancelar"));
        return toDTO(c);
    }

    // ------------------------------------------------------------------ internos

    private void preencher(CampanhaMailing c, CampanhaRequestDTO dto) {
        c.setNome(dto.nome().trim());
        c.setAssunto(vazioNulo(dto.assunto()));
        c.setPreHeader(vazioNulo(dto.preHeader()));
        c.setRemetenteNome(vazioNulo(dto.remetenteNome()));
        String remetente = vazioNulo(dto.remetenteEmail());
        if (remetente != null && !remetentes.verificado(c.getUnidadeId(), remetente)) {
            throw new NegocioException("REMETENTE_NAO_VERIFICADO",
                    "Escolha um remetente confirmado da unidade (ou o endereço padrão do sistema).");
        }
        c.setRemetenteEmail(remetente == null ? null : EmailsMailing.normalizar(remetente));
        c.setResponderPara(vazioNulo(dto.responderPara()) == null ? null : EmailsMailing.normalizar(dto.responderPara()));
        c.setTipoDestinatario(dto.tipoDestinatario());
        c.setRastrearAberturas(Boolean.TRUE.equals(dto.rastrearAberturas()));
        c.setRastrearCliques(Boolean.TRUE.equals(dto.rastrearCliques()));
        c.getCategoriaIds().clear();
        c.getContatoIds().clear();
        c.setEmailAvulso(null);
        c.setNomeAvulso(null);
        switch (dto.tipoDestinatario()) {
            case CATEGORIAS -> {
                if (dto.categoriaIds() != null) {
                    var lista = categorias.findAllById(dto.categoriaIds());
                    if (lista.stream().anyMatch(x -> !x.getUnidadeId().equals(c.getUnidadeId()))) {
                        throw new NegocioException("CATEGORIA_INVALIDA", "Categoria de outra unidade.");
                    }
                    lista.forEach(x -> c.getCategoriaIds().add(x.getId()));
                }
            }
            case CONTATOS -> {
                if (dto.contatoIds() != null) {
                    if (dto.contatoIds().size() > DestinatariosCampanha.MAX_CONTATOS_ESCOLHIDOS) {
                        throw new NegocioException("CONTATOS_LIMITE", "Escolha no máximo "
                                + DestinatariosCampanha.MAX_CONTATOS_ESCOLHIDOS + " contatos; para mais, use categorias.");
                    }
                    contatos.findByIdInAndUnidadeId(dto.contatoIds(), c.getUnidadeId())
                            .forEach(x -> c.getContatoIds().add(x.getId()));
                }
            }
            case INDIVIDUAL -> {
                if (dto.contatoIds() != null && !dto.contatoIds().isEmpty()) {
                    contatos.findByIdInAndUnidadeId(List.of(dto.contatoIds().get(0)), c.getUnidadeId())
                            .forEach(x -> c.getContatoIds().add(x.getId()));
                } else if (vazioNulo(dto.emailAvulso()) != null) {
                    String e = EmailsMailing.normalizar(dto.emailAvulso());
                    if (!EmailsMailing.valido(e)) {
                        throw new NegocioException("EMAIL_INVALIDO", "E-mail inválido: " + dto.emailAvulso().trim());
                    }
                    c.setEmailAvulso(e);
                    c.setNomeAvulso(vazioNulo(dto.nomeAvulso()));
                }
            }
        }
    }

    private void copiarTemplate(CampanhaMailing c, Long templateId) {
        TemplateMailing t = templateVisivel(templateId, c.getUnidadeId());
        c.setTemplateOrigemId(t.getId());
        c.setConteudoJson(t.getConteudoJson());
        c.setMjml(t.getConteudoJson() == null ? t.getMjml() : null);
        c.setHtmlCompilado(t.getHtmlCompilado());
        if (c.getAssunto() == null) {
            c.setAssunto(t.getAssunto());
        }
        if (c.getPreHeader() == null) {
            c.setPreHeader(t.getPreHeader());
        }
    }

    private TemplateMailing templateVisivel(Long templateId, Long unidadeId) {
        return templates.findById(templateId)
                .filter(t -> t.getUnidadeId() == null ? t.visivelPara(empresaDaUnidade.id(unidadeId))
                        : t.getUnidadeId().equals(unidadeId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Template", templateId));
    }

    private void exigirPronta(CampanhaMailing c) {
        VerificacaoEmailDTO v = verificar(c);
        if (!v.podeEnviar()) {
            String erros = String.join(" ", v.itens().stream()
                    .filter(i -> i.nivel() == ChecagemEmailDTO.Nivel.ERRO).map(ChecagemEmailDTO::mensagem).toList());
            throw new NegocioException("CAMPANHA_NAO_PRONTA", erros);
        }
    }

    private CampanhaMailing carregar(Long id) {
        CampanhaMailing c = repository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Campanha", id));
        acesso.exigir(c.getUnidadeId());
        return c;
    }

    private CampanhaMailing travar(Long id) {
        CampanhaMailing c = repository.travar(id).orElseThrow(() -> new RecursoNaoEncontradoException("Campanha", id));
        acesso.exigir(c.getUnidadeId());
        return c;
    }

    private CampanhaMailing editavel(Long id) {
        return exigirEditavel(carregar(id));
    }

    private CampanhaMailing travarEditavel(Long id) {
        return exigirEditavel(travar(id));
    }

    private static CampanhaMailing exigirEditavel(CampanhaMailing c) {
        if (!c.getStatus().editavel()) {
            throw new NegocioException("CAMPANHA_STATUS", "A campanha já foi disparada e não pode mais ser alterada.");
        }
        return c;
    }

    private String nomeUnidade(Long unidadeId) {
        return unidades.findById(unidadeId).map(u -> u.getNome())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId));
    }

    private static String vazioNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static Map<String, Object> auditavel(CampanhaMailing c) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("nome", c.getNome());
        m.put("assunto", c.getAssunto());
        m.put("status", c.getStatus());
        m.put("tipoDestinatario", c.getTipoDestinatario());
        m.put("categorias", List.copyOf(c.getCategoriaIds()));
        m.put("contatos", c.getContatoIds().size());
        m.put("agendadaPara", c.getAgendadaPara() == null ? null : c.getAgendadaPara().toString());
        return m;
    }

    static CampanhaResumoDTO resumo(CampanhaMailing c) {
        return new CampanhaResumoDTO(c.getId(), c.getUnidadeId(), c.getNome(), c.getAssunto(), c.getStatus(),
                c.getTipoDestinatario(), c.getAgendadaPara(), c.getIniciadaEm(), c.getConcluidaEm(),
                c.getTotalDestinatarios(), c.getTotalEnviados(), c.getTotalFalhas(), c.getTotalIgnorados(),
                c.isRastrearAberturas(), c.isRastrearCliques(), c.getTotalAberturas(), c.getTotalCliques(),
                c.getCriadoEm(), c.getAtualizadoEm());
    }

    static CampanhaEnvioDTO envioDTO(CampanhaEnvio e) {
        return new CampanhaEnvioDTO(e.getId(), e.getContatoId(), e.getEmail(), e.getNome(), e.getStatus(),
                e.getTentativas(), e.getErro(), e.getEnviadoEm(), e.getAbertoEm(), e.getTotalAberturas(),
                e.getClicadoEm(), e.getTotalCliques(), e.getDescadastradoEm(), e.getBounceEm());
    }

    private CampanhaDTO toDTO(CampanhaMailing c) {
        List<CampanhaDTO.Categoria> cats = c.getCategoriaIds().isEmpty() ? List.of()
                : categorias.findAllById(c.getCategoriaIds()).stream()
                        .map(x -> new CampanhaDTO.Categoria(x.getId(), x.getNome(), x.getCor())).toList();
        List<CampanhaDTO.Contato> cts = c.getContatoIds().isEmpty() ? List.of()
                : contatos.findAllById(c.getContatoIds()).stream()
                        .map(x -> new CampanhaDTO.Contato(x.getId(), x.getNome(), x.getEmail())).toList();
        JsonNode conteudo = c.getConteudoJson() == null ? null : json.readTree(c.getConteudoJson());
        int pendentes = c.getStatus().disparada()
                ? disparo.contagem(c.getId()).get(StatusEnvioCampanha.PENDENTE).intValue()
                : 0;
        return new CampanhaDTO(c.getId(), c.getUnidadeId(), c.getNome(), c.getAssunto(), c.getPreHeader(),
                c.getRemetenteNome(), c.getRemetenteEmail(), c.getResponderPara(), c.getTemplateOrigemId(), conteudo,
                c.getMjml(), c.getHtmlCompilado(), c.getTipoDestinatario(), cats, cts, c.getEmailAvulso(),
                c.getNomeAvulso(), c.getStatus(), c.getAgendadaPara(), c.isRastrearAberturas(), c.isRastrearCliques(),
                c.getTotalDestinatarios(), c.getTotalEnviados(), c.getTotalFalhas(), c.getTotalIgnorados(),
                c.getTotalAberturas(), c.getTotalCliques(), c.getTotalDescadastros(), pendentes,
                c.getIniciadaEm(), c.getPausadaEm(), c.getConcluidaEm(), c.getCriadoEm(), c.getAtualizadoEm());
    }
}
