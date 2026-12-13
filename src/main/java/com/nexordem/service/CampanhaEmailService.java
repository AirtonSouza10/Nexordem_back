package com.nexordem.service;

import com.nexordem.hub.EmpresaDaUnidade;
import com.nexordem.dto.ConteudoModeloCampanhaDTO;
import com.nexordem.dto.ModeloEmailEventoDTO;
import com.nexordem.mailing.service.EditorEmailService;
import com.nexordem.mailing.email.SanitizadorHtmlEmail;
import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.variaveis.Condicoes;
import com.nexordem.variaveis.MotorVariaveis;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.certificado.ContextoCertificado;
import com.nexordem.dto.AnexoCampanhaDTO;
import com.nexordem.dto.CampanhaEmailRequestDTO;
import com.nexordem.dto.DestinatarioCampanhaDTO;
import com.nexordem.dto.DestinatariosCampanhaDTO;
import com.nexordem.dto.ElegivelCertificadoDTO;
import com.nexordem.dto.EmailMensagemDTO;
import com.nexordem.dto.EnvioEmailDTO;
import com.nexordem.dto.FiltroDestinatariosDTO;
import com.nexordem.dto.PreviaEmailDTO;
import com.nexordem.email.ContextoEmail;
import com.nexordem.email.TemplateEmail;
import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.Certificado;
import com.nexordem.entidade.EmailMensagem;
import com.nexordem.entidade.EnvioEmail;
import com.nexordem.entidade.EquipeEvento;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.ModeloEmail;
import com.nexordem.entidade.Pessoa;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.enumerator.FuncaoEquipe;
import com.nexordem.enumerator.GrupoDestinatario;
import com.nexordem.enumerator.StatusCertificado;
import com.nexordem.enumerator.StatusEmail;
import com.nexordem.enumerator.StatusEnvioEmail;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.ArquivoRepository;
import com.nexordem.repository.CertificadoRepository;
import com.nexordem.repository.EmailMensagemRepository;
import com.nexordem.repository.EnvioEmailRepository;
import com.nexordem.repository.EquipeEventoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.ModeloEmailRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.security.EventoAcessoService;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Campanhas de e-mail do evento: escolhe os destinatarios por grupos, escreve (ou usa um modelo), anexa o
 * certificado de cada um e arquivos extras, e envia na hora ou no horario agendado. Cada destinatario vira uma
 * mensagem da fila (limite por minuto e novas tentativas ja ficam por conta dela).
 */
@Service
public class CampanhaEmailService {

    private static final Logger log = LoggerFactory.getLogger(CampanhaEmailService.class);
    private static final String ENTIDADE = "EnvioEmail";
    static final String SEM_EMAIL = "Sem e-mail cadastrado";
    static final String DESCADASTRADO = "Pediu para não receber comunicados";
    static final String SEM_CERTIFICADO = "Sem certificado válido";
    static final String REPETIDO = "E-mail repetido (já recebe por outra pessoa)";

    private final EnvioEmailRepository repository;
    private final EmpresaDaUnidade empresaDaUnidade;
    private final EmailMensagemRepository mensagens;
    private final InscricaoEventoRepository inscricoes;
    private final EquipeEventoRepository equipes;
    private final CertificadoRepository certificadosRepo;
    private final ModeloEmailRepository modelos;
    private final ArquivoRepository arquivosRepo;
    private final UsuarioRepository usuarios;
    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final EscopoUnidadeService escopo;
    private final CertificadoService certificados;
    private final ContextoEmail contexto;
    private final ContextoCertificado contextoCertificado;
    private final TemplateEmail template;
    private final FilaEmailService fila;
    private final DescadastroService descadastro;
    private final ArquivoService arquivos;
    private final AuditoriaService auditoria;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final com.nexordem.variaveis.VariavelRegistry variaveis;

    /** Templates da galeria do editor visual (divulgacao e comunicado). */
    @org.springframework.beans.factory.annotation.Autowired
    private TemplateMailingRepository templatesMailing;

    @org.springframework.beans.factory.annotation.Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    public CampanhaEmailService(EnvioEmailRepository repository, EmailMensagemRepository mensagens,
            InscricaoEventoRepository inscricoes, EquipeEventoRepository equipes,
            CertificadoRepository certificadosRepo, ModeloEmailRepository modelos, ArquivoRepository arquivosRepo,
            UsuarioRepository usuarios, EventoService eventoService, EventoAcessoService acesso,
            EscopoUnidadeService escopo, CertificadoService certificados, ContextoEmail contexto,
            ContextoCertificado contextoCertificado, TemplateEmail template, FilaEmailService fila,
            DescadastroService descadastro, ArquivoService arquivos, AuditoriaService auditoria, ObjectMapper json,
            PlatformTransactionManager transacoes, com.nexordem.variaveis.VariavelRegistry variaveis,
            EmpresaDaUnidade empresaDaUnidade) {
        this.repository = repository;
        this.empresaDaUnidade = empresaDaUnidade;
        this.mensagens = mensagens;
        this.inscricoes = inscricoes;
        this.equipes = equipes;
        this.certificadosRepo = certificadosRepo;
        this.modelos = modelos;
        this.arquivosRepo = arquivosRepo;
        this.usuarios = usuarios;
        this.eventoService = eventoService;
        this.acesso = acesso;
        this.escopo = escopo;
        this.certificados = certificados;
        this.contexto = contexto;
        this.contextoCertificado = contextoCertificado;
        this.template = template;
        this.fila = fila;
        this.descadastro = descadastro;
        this.arquivos = arquivos;
        this.auditoria = auditoria;
        this.json = json;
        this.tx = new TransactionTemplate(transacoes);
        this.variaveis = variaveis;
    }

    /** Uma pessoa do filtro, com o que for preciso para montar o e-mail dela. */
    record Alvo(InscricaoEvento inscricao, EquipeEvento equipe, Pessoa pessoa, Long certificadoId, String origem,
            String motivo) {

        Alvo comMotivo(String m) {
            return new Alvo(inscricao, equipe, pessoa, certificadoId, origem, m);
        }
    }

    // ------------------------------------------------------------------ destinatarios e previa

    @Transactional(readOnly = true)
    public DestinatariosCampanhaDTO destinatarios(Long eventoId, FiltroDestinatariosDTO filtro, boolean anexar) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        List<Alvo> alvos = resolver(e, filtro, anexar);
        List<DestinatarioCampanhaDTO> lista = alvos.stream().map(a -> new DestinatarioCampanhaDTO(
                a.inscricao() == null ? null : a.inscricao().getId(), a.equipe() == null ? null : a.equipe().getId(),
                a.pessoa().getId(), a.pessoa().getNomeCompleto(), a.pessoa().getEmail(), a.origem(), a.motivo()))
                .toList();
        int recebem = (int) alvos.stream().filter(a -> a.motivo() == null).count();
        return new DestinatariosCampanhaDTO(lista, recebem, lista.size() - recebem);
    }

    /** O e-mail como sai para um destinatario real (o primeiro que recebe, ou o do indice). */
    @Transactional(readOnly = true)
    public PreviaEmailDTO previsualizar(Long eventoId, CampanhaEmailRequestDTO dto) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        validarTexto(dto.assunto(), dto.corpoHtml(), dto.preHeader());
        Conteudo conteudo = Conteudo.de(dto);
        List<Alvo> recebem = resolver(e, dto.filtro(), Boolean.TRUE.equals(dto.anexarCertificado())).stream()
                .filter(a -> a.motivo() == null).toList();
        if (recebem.isEmpty()) {
            throw new NegocioException("SEM_DESTINATARIOS", "Nenhum destinatário recebe com este filtro.");
        }
        int i = dto.indice() == null ? 0 : Math.floorMod(dto.indice(), recebem.size());
        Alvo a = recebem.get(i);
        Renderizado r = renderizar(e, a, conteudo, false);
        return new PreviaEmailDTO(r.assunto(), r.corpo().replace(TemplateEmail.LINK_DESCADASTRO, "#"),
                a.pessoa().getNomeCompleto() + " (" + (i + 1) + " de " + recebem.size() + ")");
    }

    @Transactional
    public AnexoCampanhaDTO receberAnexo(Long eventoId, MultipartFile arquivo) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        Arquivo a = arquivos.receber(arquivo, TipoUpload.IMAGEM_OU_PDF, false);
        return toDTO(a);
    }

    // ------------------------------------------------------------------ criar, acompanhar, cancelar

    @Transactional
    public EnvioEmailDTO criar(Long eventoId, CampanhaEmailRequestDTO dto) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        validarTexto(dto.assunto(), dto.corpoHtml(), dto.preHeader());
        LocalDateTime agora = LocalDateTime.now();
        if (dto.agendadoPara() != null) {
            if (dto.agendadoPara().isBefore(agora.plusMinutes(1))) {
                throw new NegocioException("AGENDAMENTO_INVALIDO", "Agende para pelo menos 1 minuto a partir de agora.");
            }
            if (dto.agendadoPara().isAfter(agora.plusDays(180))) {
                throw new NegocioException("AGENDAMENTO_INVALIDO", "Agende para no máximo 180 dias a partir de hoje.");
            }
        }
        boolean anexar = Boolean.TRUE.equals(dto.anexarCertificado());
        List<Alvo> alvos = resolver(e, dto.filtro(), anexar);
        if (alvos.stream().noneMatch(a -> a.motivo() == null)) {
            throw new NegocioException("SEM_DESTINATARIOS", "Nenhum destinatário recebe com este filtro.");
        }
        Long modeloId = null;
        if (dto.modeloId() != null) {
            ModeloEmail m = modelos.findById(dto.modeloId())
                    .filter(x -> x.getUnidade() == null || x.getUnidade().getId().equals(e.getUnidade().getId()))
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Modelo de e-mail", dto.modeloId()));
            modeloId = m.getId();
        }
        List<UUID> anexos = dto.anexos() == null ? List.of() : dto.anexos().stream().distinct().toList();
        Long usuario = escopo.usuarioLogado().getId();
        for (UUID id : anexos) {
            arquivosRepo.findById(id).filter(a -> usuario.equals(a.getCriadoPor()))
                    .orElseThrow(() -> new NegocioException("ANEXO_INVALIDO", "Anexo não encontrado. Envie de novo."));
        }

        EnvioEmail env = new EnvioEmail();
        env.setEventoId(e.getId());
        env.setModeloId(modeloId);
        env.setAssunto(dto.assunto().trim());
        boolean visual = Boolean.TRUE.equals(dto.visual());
        env.setVisual(visual);
        env.setCorpoHtml(visual ? SanitizadorHtmlEmail.limpar(dto.corpoHtml()) : dto.corpoHtml());
        env.setEditorJson(visual && dto.editorJson() != null && !dto.editorJson().isNull()
                ? json.writeValueAsString(dto.editorJson()) : null);
        env.setPreHeader(visual && dto.preHeader() != null && !dto.preHeader().isBlank() ? dto.preHeader().trim() : null);
        env.setTemplateId(visual ? modeloDeCampanha(e, dto.templateId()) : null);
        env.setFiltro(json.writeValueAsString(dto.filtro()));
        env.setAnexarCertificado(anexar);
        env.setAnexosExtras(anexos.isEmpty() ? null : json.writeValueAsString(anexos));
        env.setCriadoPor(usuario);
        env.setAgendadoPara(dto.agendadoPara());
        env.setStatus(dto.agendadoPara() == null ? StatusEnvioEmail.ENVIANDO : StatusEnvioEmail.AGENDADO);
        repository.saveAndFlush(env);
        if (env.getStatus() == StatusEnvioEmail.ENVIANDO) {
            iniciar(env, e);
        }
        EnvioEmailDTO r = toDTO(env);
        auditoria.registrar(ENTIDADE, env.getId(), AcaoAuditoria.CRIACAO, null, resumo(env));
        return r;
    }

    @Transactional(readOnly = true)
    public List<EnvioEmailDTO> listar(Long eventoId) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        return repository.findByEventoIdOrderByIdDesc(eventoId).stream().map(this::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public EnvioEmailDTO detalhe(Long eventoId, Long id) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        return toDTO(carregar(eventoId, id));
    }

    @Transactional(readOnly = true)
    public Page<EmailMensagemDTO> mensagens(Long eventoId, Long id, StatusEmail status, Pageable pageable) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        carregar(eventoId, id);
        return mensagens.daCampanha(id, status, pageable).map(EmailEventoService::toDTO);
    }

    /** Agendada: nao sai. Enviando: o que ainda nao saiu fica cancelado. */
    @Transactional
    public EnvioEmailDTO cancelar(Long eventoId, Long id) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        EnvioEmail env = carregar(eventoId, id);
        if (env.getStatus() != StatusEnvioEmail.AGENDADO && env.getStatus() != StatusEnvioEmail.ENVIANDO) {
            throw new NegocioException("ENVIO_ENCERRADO", "Esta campanha já terminou.");
        }
        Map<String, Object> antes = resumo(env);
        for (EmailMensagem m : mensagens.findByEnvioIdAndStatus(id, StatusEmail.PENDENTE)) {
            m.setStatus(StatusEmail.CANCELADO);
        }
        env.setStatus(StatusEnvioEmail.CANCELADO);
        env.setConcluidoEm(LocalDateTime.now());
        repository.saveAndFlush(env);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, resumo(env));
        return toDTO(env);
    }

    @Transactional
    public EnvioEmailDTO reenviarFalhas(Long eventoId, Long id) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        EnvioEmail env = carregar(eventoId, id);
        List<EmailMensagem> falhas = mensagens.findByEnvioIdAndStatus(id, StatusEmail.FALHA);
        if (falhas.isEmpty()) {
            throw new NegocioException("SEM_FALHAS", "Não há e-mails com falha nesta campanha.");
        }
        falhas.forEach(fila::reenviar);
        if (env.getStatus() == StatusEnvioEmail.CONCLUIDO_COM_FALHAS || env.getStatus() == StatusEnvioEmail.CONCLUIDO) {
            env.setStatus(StatusEnvioEmail.ENVIANDO);
            env.setConcluidoEm(null);
        }
        repository.saveAndFlush(env);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.ENVIO, null,
                Map.of("acao", "reenvio-falhas", "quantidade", falhas.size()));
        return toDTO(env);
    }

    // ------------------------------------------------------------------ agendador

    /** Comeca as campanhas agendadas que chegaram na hora. Cada uma na sua transacao. */
    public int iniciarAgendadas() {
        List<Long> ids = tx.execute(s -> repository
                .findByStatusAndAgendadoParaLessThanEqual(StatusEnvioEmail.AGENDADO, LocalDateTime.now()).stream()
                .map(EnvioEmail::getId).toList());
        int n = 0;
        for (Long id : ids == null ? List.<Long>of() : ids) {
            try {
                Boolean ok = tx.execute(s -> {
                    if (repository.reservar(id) == 0) {
                        return false; // outro processo pegou (ou foi cancelada)
                    }
                    EnvioEmail env = repository.findById(id).orElseThrow();
                    iniciar(env, eventoService.carregar(env.getEventoId()));
                    return true;
                });
                if (Boolean.TRUE.equals(ok)) {
                    n++;
                }
            } catch (RuntimeException ex) {
                log.warn("Campanha {} nao iniciou: {}", id, ex.getMessage());
                tx.executeWithoutResult(s -> repository.findById(id).ifPresent(env -> {
                    env.setStatus(StatusEnvioEmail.CONCLUIDO_COM_FALHAS);
                    env.setIgnorados(json.writeValueAsString(List.of(new EnvioEmailDTO.Ignorado("Campanha",
                            "Não foi possível começar o envio: " + ex.getMessage()))));
                    env.setConcluidoEm(LocalDateTime.now());
                }));
            }
        }
        return n;
    }

    /** Campanhas em envio sem nada mais na fila passam a concluidas. */
    @Transactional
    public int encerrarConcluidas() {
        int n = 0;
        for (EnvioEmail env : repository.findByStatus(StatusEnvioEmail.ENVIANDO)) {
            Map<StatusEmail, Long> c = contagem(env.getId());
            if (c.get(StatusEmail.PENDENTE) + c.get(StatusEmail.ENVIANDO) > 0) {
                continue;
            }
            env.setStatus(c.get(StatusEmail.FALHA) > 0 ? StatusEnvioEmail.CONCLUIDO_COM_FALHAS
                    : StatusEnvioEmail.CONCLUIDO);
            env.setConcluidoEm(LocalDateTime.now());
            n++;
        }
        return n;
    }

    // ------------------------------------------------------------------ internos

    /** Gera uma mensagem na fila para cada destinatario que recebe; guarda quem ficou de fora. */
    private void iniciar(EnvioEmail env, Evento e) {
        FiltroDestinatariosDTO filtro = json.readValue(env.getFiltro(), FiltroDestinatariosDTO.class);
        List<Alvo> alvos = resolver(e, filtro, env.isAnexarCertificado());
        List<UUID> extras = env.getAnexosExtras() == null ? List.of()
                : json.readValue(env.getAnexosExtras(), new TypeReference<List<UUID>>() {
                });
        List<EnvioEmailDTO.Ignorado> ignorados = new ArrayList<>();
        int total = 0;
        for (Alvo a : alvos) {
            if (a.motivo() != null) {
                ignorados.add(new EnvioEmailDTO.Ignorado(a.pessoa().getNomeCompleto(), a.motivo()));
                continue;
            }
            Renderizado r = renderizar(e, a, Conteudo.de(env), true);
            EmailMensagem m = new EmailMensagem();
            m.setEventoId(e.getId());
            m.setEnvioId(env.getId());
            m.setInscricaoId(a.inscricao() == null ? null : a.inscricao().getId());
            m.setPessoaId(a.pessoa().getId());
            m.setFinalidade(FinalidadeEmail.COMUNICADO);
            m.setDestinatario(a.pessoa().getEmail().trim());
            m.setNomeDestinatario(a.pessoa().getNomeCompleto());
            m.setAssunto(r.assunto());
            m.setCorpoHtml(r.corpo());
            String chave = "CAMPANHA:" + env.getId() + ":" + DescadastroService.normalizar(a.pessoa().getEmail());
            m.setChave(chave.length() > 150 ? chave.substring(0, 150) : chave);
            List<FilaEmailService.Anexo> anexos = new ArrayList<>();
            if (a.inscricao() != null && r.corpo().contains("cid:" + ContextoEmail.CID_QRCODE)) {
                anexos.add(new FilaEmailService.Anexo("QRCODE", a.inscricao().getCodigo()));
            }
            if (env.isAnexarCertificado()) {
                anexos.add(new FilaEmailService.Anexo("CERTIFICADO", String.valueOf(a.certificadoId())));
            }
            for (UUID id : extras) {
                anexos.add(new FilaEmailService.Anexo("ARQUIVO", id.toString()));
            }
            if (fila.enfileirar(m, anexos)) {
                total++;
            }
        }
        env.setTotalDestinatarios(total);
        env.setIgnorados(ignorados.isEmpty() ? null : json.writeValueAsString(ignorados));
        env.setIniciadoEm(LocalDateTime.now());
        if (total == 0) {
            env.setStatus(StatusEnvioEmail.CONCLUIDO);
            env.setConcluidoEm(LocalDateTime.now());
        }
        repository.saveAndFlush(env);
    }

    /**
     * Junta os grupos e as escolhas manuais, uma vez por pessoa (inscricao antes da equipe), e marca quem fica de
     * fora: sem e-mail, e-mail repetido, descadastrado ou, com certificado em anexo, sem certificado valido.
     */
    List<Alvo> resolver(Evento e, FiltroDestinatariosDTO f, boolean anexar) {
        Set<GrupoDestinatario> grupos = f == null || f.grupos() == null ? Set.of() : f.grupos();
        Set<Long> categorias = f == null || f.categoriaIds() == null ? Set.of() : new HashSet<>(f.categoriaIds());
        Set<Long> inscManuais = f == null || f.inscricaoIds() == null ? Set.of() : new HashSet<>(f.inscricaoIds());
        Set<Long> eqManuais = f == null || f.equipeIds() == null ? Set.of() : new HashSet<>(f.equipeIds());

        CertificadoService.Levantamento l = certificados.levantar(e);
        Map<Long, ElegivelCertificadoDTO> porInscricao = l.participantes().stream()
                .collect(Collectors.toMap(ElegivelCertificadoDTO::inscricaoId, Function.identity(), (a, b) -> a));
        Map<Long, Long> validosPorInscricao = new HashMap<>();
        Map<Long, Long> validosPorEquipe = new HashMap<>();
        for (Certificado c : certificadosRepo.todosDoEvento(e.getId())) {
            if (c.getStatus() != StatusCertificado.VALIDO) {
                continue;
            }
            if (c.getInscricao() != null) {
                validosPorInscricao.put(c.getInscricao().getId(), c.getId());
            } else if (c.getEquipe() != null) {
                validosPorEquipe.put(c.getEquipe().getId(), c.getId());
            }
        }

        Map<Long, Alvo> alvos = new LinkedHashMap<>();
        for (InscricaoEvento i : inscricoes.listarPorStatus(e.getId(), EnumSet.allOf(StatusInscricao.class))) {
            Long cert = validosPorInscricao.get(i.getId());
            String origem = origem(i, porInscricao.get(i.getId()), cert != null, grupos);
            boolean porGrupo = origem != null
                    && (categorias.isEmpty() || categorias.contains(i.getCategoria().getId()));
            if (!porGrupo && !inscManuais.contains(i.getId())) {
                continue;
            }
            alvos.putIfAbsent(i.getPessoa().getId(), new Alvo(i, null, i.getPessoa(), cert,
                    porGrupo ? origem : "Escolhido(a) na lista", null));
        }
        for (EquipeEvento q : equipes.listarDoEvento(e.getId())) {
            Long cert = validosPorEquipe.get(q.getId());
            String funcao = ContextoCertificado.funcao(q.getFuncao(), q.getFuncaoDescricao());
            String origem = null;
            if (grupos.contains(GrupoDestinatario.PALESTRANTES) && q.getFuncao() == FuncaoEquipe.PALESTRANTE) {
                origem = "Palestrante";
            } else if (grupos.contains(GrupoDestinatario.EQUIPE) && q.getFuncao() != FuncaoEquipe.CHECKIN) {
                origem = "Equipe: " + funcao;
            } else if (grupos.contains(GrupoDestinatario.COM_CERTIFICADO) && cert != null) {
                origem = "Com certificado (" + funcao + ")";
            } else if (eqManuais.contains(q.getId())) {
                origem = "Escolhido(a) na lista";
            }
            if (origem == null) {
                continue;
            }
            alvos.putIfAbsent(q.getPessoa().getId(), new Alvo(null, q, q.getPessoa(), cert, origem, null));
        }

        Set<String> bloqueados = descadastro.descadastrados(empresaDaUnidade.id(e.getUnidade().getId()), alvos.values().stream()
                .map(a -> a.pessoa().getEmail()).filter(x -> x != null && !x.isBlank()).toList());
        Set<String> usados = new HashSet<>();
        List<Alvo> r = new ArrayList<>();
        for (Alvo a : alvos.values()) {
            String email = a.pessoa().getEmail();
            String normal = DescadastroService.normalizar(email);
            if (email == null || email.isBlank()) {
                r.add(a.comMotivo(SEM_EMAIL));
            } else if (bloqueados.contains(normal)) {
                r.add(a.comMotivo(DESCADASTRADO));
            } else if (anexar && a.certificadoId() == null) {
                r.add(a.comMotivo(SEM_CERTIFICADO));
            } else if (!usados.add(normal)) {
                r.add(a.comMotivo(REPETIDO));
            } else {
                r.add(a);
            }
        }
        r.sort((x, y) -> {
            int c = Boolean.compare(x.motivo() != null, y.motivo() != null);
            return c != 0 ? c : String.CASE_INSENSITIVE_ORDER.compare(x.pessoa().getNomeCompleto(),
                    y.pessoa().getNomeCompleto());
        });
        return r;
    }

    /** Primeiro grupo marcado em que a inscricao entra (nulo: em nenhum). */
    private static String origem(InscricaoEvento i, ElegivelCertificadoDTO d, boolean comCertificado,
            Set<GrupoDestinatario> grupos) {
        boolean confirmada = i.getStatus() == StatusInscricao.CONFIRMADA;
        int freq = d == null || d.frequencia() == null ? 0 : d.frequencia();
        if (grupos.contains(GrupoDestinatario.CONFIRMADOS) && confirmada) {
            return "Inscrição confirmada";
        }
        if (grupos.contains(GrupoDestinatario.PRESENTES) && confirmada && freq > 0) {
            return "Presente (" + freq + "%)";
        }
        if (grupos.contains(GrupoDestinatario.AUSENTES) && confirmada && freq == 0) {
            return "Ausente";
        }
        if (grupos.contains(GrupoDestinatario.ELEGIVEIS_CERTIFICADO) && d != null && d.elegivel()) {
            return "Elegível ao certificado";
        }
        if (grupos.contains(GrupoDestinatario.COM_CERTIFICADO) && comCertificado) {
            return "Com certificado";
        }
        if (grupos.contains(GrupoDestinatario.PENDENTES_PAGAMENTO)
                && i.getStatus() == StatusInscricao.PENDENTE_PAGAMENTO) {
            return "Aguardando pagamento";
        }
        if (grupos.contains(GrupoDestinatario.PENDENTES_APROVACAO)
                && i.getStatus() == StatusInscricao.PENDENTE_APROVACAO) {
            return "Aguardando conferência do comprovante";
        }
        if (grupos.contains(GrupoDestinatario.LISTA_ESPERA) && i.getStatus() == StatusInscricao.LISTA_ESPERA) {
            return "Lista de espera";
        }
        return null;
    }

    record Renderizado(String assunto, String corpo) {
    }

    /** O que a campanha envia: texto simples (com o layout padrao) ou documento do editor visual. */
    record Conteudo(String assunto, String corpo, boolean visual, String preHeader) {

        static Conteudo de(CampanhaEmailRequestDTO d) {
            return new Conteudo(d.assunto(), d.corpoHtml(), Boolean.TRUE.equals(d.visual()), d.preHeader());
        }

        static Conteudo de(EnvioEmail env) {
            return new Conteudo(env.getAssunto(), env.getCorpoHtml(), env.isVisual(), env.getPreHeader());
        }
    }

    private Renderizado renderizar(Evento e, Alvo a, Conteudo c, boolean paraEnvio) {
        ContextoEmail.Contexto ctx = a.inscricao() != null ? contexto.daInscricao(a.inscricao(), paraEnvio)
                : contexto.daPessoa(a.pessoa(), e);
        String codigo = "";
        String url = "";
        if (a.certificadoId() != null) {
            Certificado cert = certificadosRepo.findById(a.certificadoId()).orElse(null);
            if (cert != null) {
                codigo = cert.getCodigoValidacao();
                url = contextoCertificado.urlValidacao(codigo);
            }
        }
        ctx.valores().put("certificado.codigo", codigo);
        ctx.valores().put("certificado.urlValidacao", url);
        if (c.visual()) {
            return renderizarVisual(c, ctx.valores(), ctx.brutos());
        }
        return new Renderizado(template.assunto(c.assunto(), ctx.valores()),
                template.corpoComunicado(c.corpo(), ctx.valores(), ctx.brutos(), ctx.marca()));
    }

    /**
     * Campanha feita no editor visual: o documento ja vem completo. Os links de descadastro e preferencias do
     * rodape viram o descadastro da campanha; se o documento nao tiver um, o rodape ganha o link.
     */
    static Renderizado renderizarVisual(Conteudo c, Map<String, String> valoresOriginais, Map<String, String> brutos) {
        Map<String, String> v = new HashMap<>(valoresOriginais);
        v.put("link.descadastro", TemplateEmail.LINK_DESCADASTRO);
        v.put("link.preferencias", TemplateEmail.LINK_DESCADASTRO);
        v.put("link.verNoNavegador", "");
        String limpo = SanitizadorHtmlEmail.limpar(c.corpo());
        String corpo = MotorVariaveis.html(Condicoes.aplicar(limpo, v, brutos), v, brutos);
        String pre = c.preHeader() == null ? "" : MotorVariaveis.texto(Condicoes.secoes(c.preHeader(), v, brutos), v);
        corpo = garantirDescadastro(EditorEmailService.inserirPreHeader(corpo, pre));
        String assunto = MotorVariaveis.texto(Condicoes.secoes(c.assunto(), v, brutos), v).replaceAll("\\s+", " ").trim();
        return new Renderizado(assunto.length() > 250 ? assunto.substring(0, 250) : assunto, corpo);
    }

    /** Comunicado sempre leva o descadastro: no rodape do template ou, sem rodape, no fim do e-mail. */
    static String garantirDescadastro(String html) {
        if (html.contains(TemplateEmail.LINK_DESCADASTRO)) {
            return html;
        }
        Document d = Jsoup.parse(html);
        d.outputSettings().prettyPrint(false);
        String link = "<a href=\"" + TemplateEmail.LINK_DESCADASTRO
                + "\" style=\"color:#5b6475;text-decoration:underline;\">Não quero mais receber comunicados</a>";
        Element rodape = d.selectFirst(".nx-rodape");
        Element texto = rodape == null ? null : rodape.select("div").stream()
                .filter(x -> !x.ownText().isBlank())
                .reduce((a, b) -> b).orElse(null);
        if (texto != null) {
            texto.append("<br>" + link);
        } else {
            d.body().append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\">"
                    + "<tr><td align=\"center\" style=\"padding:12px 16px 24px;font-family:-apple-system,'Segoe UI',Roboto,"
                    + "Helvetica,Arial,sans-serif;font-size:12px;line-height:1.6;color:#5b6475;\">" + link
                    + "</td></tr></table>");
        }
        return d.outerHtml();
    }

    /** Template da galeria escolhido como ponto de partida (precisa ser visivel para a unidade do evento). */
    private Long modeloDeCampanha(Evento e, Long templateId) {
        if (templateId == null) {
            return null;
        }
        return templatesMailing.modelosDeCampanha(e.getUnidade().getId()).stream()
                .filter(t -> t.getId().equals(templateId)).findFirst().map(TemplateMailing::getId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Template", templateId));
    }

    // ------------------------------------------------------------------ galeria do editor visual

    /** Modelos para comecar a campanha no editor: de divulgacao e de comunicado (de fabrica e da unidade). */
    @Transactional(readOnly = true)
    public List<ModeloEmailEventoDTO> modelos(Long eventoId) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        return templatesMailing.modelosDeCampanha(e.getUnidade().getId()).stream()
                .map(t -> new ModeloEmailEventoDTO(t.getId(), t.getNome(), t.getDescricao(), absoluta(t.getThumbnailUrl()),
                        t.isSistema(), false, t.getAssunto()))
                .toList();
    }

    /** Conteudo do modelo escolhido, para abrir no editor. */
    @Transactional(readOnly = true)
    public ConteudoModeloCampanhaDTO conteudoModelo(Long eventoId, Long templateId) {
        Evento e = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(e);
        TemplateMailing t = templatesMailing.modelosDeCampanha(e.getUnidade().getId()).stream()
                .filter(x -> x.getId().equals(templateId)).findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Template", templateId));
        return new ConteudoModeloCampanhaDTO(t.getId(), t.getNome(), t.getAssunto(), t.getPreHeader(),
                t.getConteudoJson() == null ? null : json.readTree(t.getConteudoJson()), t.getMjml(),
                t.getHtmlCompilado());
    }

    private String absoluta(String url) {
        if (url == null || url.isBlank() || url.startsWith("http")) {
            return url;
        }
        return apiUrl + url;
    }

    private void validarTexto(String assunto, String corpo, String preHeader) {
        if (assunto == null || assunto.isBlank()) {
            throw new NegocioException("ASSUNTO_OBRIGATORIO", "Informe o assunto.");
        }
        if (corpo == null || corpo.isBlank()) {
            throw new NegocioException("CORPO_OBRIGATORIO", "Escreva o texto do e-mail.");
        }
        template.validar(assunto);
        template.validar(corpo);
        variaveis.validar(com.nexordem.variaveis.ContextoVariaveis.EVENTO_INSCRICAO, null, assunto, corpo, preHeader);
    }

    private EnvioEmail carregar(Long eventoId, Long id) {
        return repository.findById(id).filter(x -> x.getEventoId().equals(eventoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Campanha de e-mail", id));
    }

    private Map<StatusEmail, Long> contagem(Long envioId) {
        Map<StatusEmail, Long> c = new java.util.EnumMap<>(StatusEmail.class);
        for (StatusEmail s : StatusEmail.values()) {
            c.put(s, 0L);
        }
        for (Object[] linha : mensagens.contarPorStatusDaCampanha(envioId)) {
            c.put((StatusEmail) linha[0], (Long) linha[1]);
        }
        return c;
    }

    private EnvioEmailDTO toDTO(EnvioEmail env) {
        Map<StatusEmail, Long> c = contagem(env.getId());
        List<AnexoCampanhaDTO> anexos = new ArrayList<>();
        if (env.getAnexosExtras() != null) {
            List<UUID> ids = json.readValue(env.getAnexosExtras(), new TypeReference<List<UUID>>() {
            });
            arquivosRepo.findAllById(ids).forEach(a -> anexos.add(toDTO(a)));
        }
        List<EnvioEmailDTO.Ignorado> ignorados = env.getIgnorados() == null ? List.of()
                : json.readValue(env.getIgnorados(), new TypeReference<List<EnvioEmailDTO.Ignorado>>() {
                });
        String autor = env.getCriadoPor() == null ? null
                : usuarios.findById(env.getCriadoPor()).map(u -> u.getNome()).orElse(null);
        return new EnvioEmailDTO(env.getId(), env.getAssunto(), env.getCorpoHtml(),
                json.readValue(env.getFiltro(), FiltroDestinatariosDTO.class), env.getStatus(), env.getAgendadoPara(),
                env.isAnexarCertificado(), anexos, env.getTotalDestinatarios(),
                c.get(StatusEmail.PENDENTE) + c.get(StatusEmail.ENVIANDO), c.get(StatusEmail.ENVIADO),
                c.get(StatusEmail.FALHA), c.get(StatusEmail.CANCELADO), ignorados, autor, env.getCriadoEm(),
                env.getIniciadoEm(), env.getConcluidoEm(), env.isVisual(), env.getPreHeader());
    }

    private static AnexoCampanhaDTO toDTO(Arquivo a) {
        return new AnexoCampanhaDTO(a.getId(), a.getNomeOriginal(), a.getContentType(), a.getTamanho());
    }

    private static Map<String, Object> resumo(EnvioEmail env) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("assunto", env.getAssunto());
        m.put("status", env.getStatus());
        m.put("agendadoPara", env.getAgendadoPara());
        m.put("anexarCertificado", env.isAnexarCertificado());
        m.put("destinatarios", env.getTotalDestinatarios());
        m.put("filtro", env.getFiltro());
        return m;
    }
}
