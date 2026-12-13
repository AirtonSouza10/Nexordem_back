package com.nexordem.service;

import java.io.IOException;
import java.io.OutputStream;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.certificado.ContextoCertificado;
import com.nexordem.certificado.TemplateCertificado;
import com.nexordem.dominio.EventosDominio;
import com.nexordem.dto.CertificadoParticipanteDTO;
import com.nexordem.dto.CertificadoResumoDTO;
import com.nexordem.dto.ConfiguracaoCertificadoDTO;
import com.nexordem.dto.ConsultaInscricaoDTO;
import com.nexordem.dto.ElegivelCertificadoDTO;
import com.nexordem.dto.EmissaoCertificadosDTO;
import com.nexordem.dto.EmitirCertificadosDTO;
import com.nexordem.dto.EnviarCertificadosDTO;
import com.nexordem.dto.PainelCertificadosDTO;
import com.nexordem.dto.ResultadoEnvioCertificadosDTO;
import com.nexordem.dto.ValidacaoCertificadoDTO;
import com.nexordem.email.ContextoEmail;
import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.Certificado;
import com.nexordem.entidade.ConfiguracaoCertificadoEvento;
import com.nexordem.entidade.EmissaoCertificados;
import com.nexordem.entidade.EquipeEvento;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.CertificadoTemplate;
import com.nexordem.entidade.ModeloCertificado;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.SessaoEvento;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.CargaEquipe;
import com.nexordem.enumerator.FuncaoEquipe;
import com.nexordem.enumerator.StatusCertificado;
import com.nexordem.enumerator.StatusEmissao;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.enumerator.TipoCertificado;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.CertificadoRepository;
import com.nexordem.repository.ConfiguracaoCertificadoEventoRepository;
import com.nexordem.repository.EmissaoCertificadosRepository;
import com.nexordem.repository.EquipeEventoRepository;
import com.nexordem.repository.EventoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.CertificadoTemplateRepository;
import com.nexordem.repository.ModeloCertificadoRepository;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.security.UsuarioLogadoUtil;
import com.nexordem.utils.CpfUtils;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Certificados do evento: configuracao, quem tem direito, emissao (individual e em lote, em segundo plano),
 * reemissao, revogacao, download, envio por e-mail e validacao publica.
 */
@Service
@RequiredArgsConstructor
public class CertificadoService {

    /** Quem recebe: um inscrito (participante) ou uma linha da equipe. */
    /** comissaoId: so no termo de posse (um termo por inscricao e comissao). */
    public record Alvo(Long inscricaoId, Long equipeId, Long comissaoId) {

        public Alvo(Long inscricaoId, Long equipeId) {
            this(inscricaoId, equipeId, null);
        }
    }

    /** PDF para download. */
    public record Pdf(String nome, byte[] conteudo) {
    }

    private static final String ENTIDADE = "Certificado";
    private static final String ENTIDADE_CONFIG = "ConfiguracaoCertificadoEvento";
    private static final String ALFABETO = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String PREFIXO_ASSINATURA = "assinatura-";
    private static final String TERMO_DE_POSSE = "Termo de posse";
    static final String MOTIVO_AUSENTE = "Não compareceu à posse";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final com.nexordem.hub.EmpresaDaUnidade empresaDaUnidade;
    private final EventoRepository eventos;
    private final EventoAcessoService acesso;
    private final CertificadoRepository repository;
    private final ConfiguracaoCertificadoEventoRepository configuracoes;
    private final ModeloCertificadoRepository modelos;
    private final EmissaoCertificadosRepository emissoes;
    private final InscricaoEventoRepository inscricoes;
    private final EquipeEventoRepository equipes;
    private final PresencaService presencas;
    private final InscricaoPublicaEventoService inscricaoPublica;
    private final TemplateCertificado template;
    private final com.nexordem.certificado.GeradorCertificado gerador;
    private final ContextoCertificado contexto;
    private final ArquivoService arquivos;
    private final AuditoriaService auditoria;
    private final EmailsAutomaticosService emails;
    private final ApplicationEventPublisher publicador;
    private final ObjectMapper json;
    private final com.nexordem.variaveis.VariavelRegistry variaveis;
    private final CertificadoTemplateRepository templates;
    private final EmissorDesignCertificado emissorDesign;
    private final com.nexordem.repository.InscricaoComissaoPosseRepository comissoesPosse;
    private final ComissaoPosseService posses;

    // ------------------------------------------------------------------ configuracao

    @Transactional(readOnly = true)
    public ConfiguracaoCertificadoDTO configuracao(Long eventoId) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        return toDTO(configuracoes.findById(eventoId).orElseGet(() -> new ConfiguracaoCertificadoEvento(eventoId)));
    }

    @Transactional
    public ConfiguracaoCertificadoDTO salvarConfiguracao(Long eventoId, ConfiguracaoCertificadoDTO dto) {
        Evento e = evento(eventoId);
        acesso.exigirGestao(e);
        ConfiguracaoCertificadoEvento c = configuracoes.findById(eventoId)
                .orElseGet(() -> new ConfiguracaoCertificadoEvento(eventoId));
        ConfiguracaoCertificadoDTO antes = c.getCriadoEm() == null ? null : toDTO(c);
        c.setModeloParticipante(modeloDoEvento(e, dto.modeloParticipanteId(), c.getModeloParticipante()));
        c.setModeloPalestrante(modeloDoEvento(e, dto.modeloPalestranteId(), c.getModeloPalestrante()));
        c.setModeloOrganizador(modeloDoEvento(e, dto.modeloOrganizadorId(), c.getModeloOrganizador()));
        c.setTemplateParticipante(templateDoEvento(e, dto.templateParticipanteId(), c.getTemplateParticipante()));
        c.setTemplatePalestrante(templateDoEvento(e, dto.templatePalestranteId(), c.getTemplatePalestrante()));
        c.setTemplateOrganizador(templateDoEvento(e, dto.templateOrganizadorId(), c.getTemplateOrganizador()));
        c.setTextoParticipante(texto(dto.textoParticipante(), ContextoCertificado.TEXTO_PARTICIPANTE));
        c.setTextoPalestrante(texto(dto.textoPalestrante(), ContextoCertificado.TEXTO_EQUIPE));
        c.setTextoOrganizador(texto(dto.textoOrganizador(), ContextoCertificado.TEXTO_EQUIPE));
        c.setAssinaturas(assinaturas(eventoId, dto.assinaturas()));
        c.setIncluirVerso(dto.incluirVerso());
        c.setCargaEquipe(dto.cargaEquipe());
        c.setEmitirAoFinalizar(dto.emitirAoFinalizar());
        c.setPosseMandato(dto.posseMandato() == null || dto.posseMandato().isBlank() ? null
                : dto.posseMandato().trim());
        configuracoes.saveAndFlush(c);
        ConfiguracaoCertificadoDTO depois = toDTO(c);
        auditoria.registrar(ENTIDADE_CONFIG, eventoId, antes == null ? AcaoAuditoria.CRIACAO : AcaoAuditoria.EDICAO,
                antes, depois);
        return depois;
    }

    /** Imagem de assinatura (privada). Devolve o id para usar na configuracao. */
    @Transactional
    public UUID receberAssinatura(Long eventoId, MultipartFile arquivo) {
        Evento e = evento(eventoId);
        acesso.exigirGestao(e);
        byte[] conteudo;
        try {
            conteudo = arquivo.getBytes();
        } catch (IOException ex) {
            throw new NegocioException("ARQUIVO_VAZIO", "Envie um arquivo.");
        }
        if (conteudo.length > 1024 * 1024) {
            throw new NegocioException("ARQUIVO_GRANDE", "A imagem da assinatura deve ter até 1 MB.");
        }
        return arquivos.gravar(conteudo, PREFIXO_ASSINATURA + eventoId + ".png", TipoUpload.IMAGEM, false).getId();
    }

    /** Imagem de assinatura usada no evento (so as que estao na configuracao). */
    @Transactional(readOnly = true)
    public Pdf assinatura(Long eventoId, UUID arquivoId) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        boolean usada = configuracoes.findById(eventoId).map(c -> contexto.lerAssinaturas(c.getAssinaturas()))
                .orElse(List.of()).stream().anyMatch(a -> arquivoId.equals(a.arquivoId()));
        if (!usada) {
            throw new RecursoNaoEncontradoException("Assinatura", arquivoId);
        }
        Arquivo a = arquivos.buscar(arquivoId);
        return new Pdf(a.getContentType(), arquivos.conteudo(a));
    }

    /** PDF de exemplo com os dados reais do evento e a configuracao ainda nao salva. */
    @Transactional(readOnly = true)
    public byte[] previsualizar(Long eventoId, TipoCertificado tipo, ConfiguracaoCertificadoDTO dto) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        ConfiguracaoCertificadoEvento c = new ConfiguracaoCertificadoEvento(eventoId);
        c.setModeloParticipante(modeloDoEvento(e, dto.modeloParticipanteId(), null));
        c.setModeloPalestrante(modeloDoEvento(e, dto.modeloPalestranteId(), null));
        c.setModeloOrganizador(modeloDoEvento(e, dto.modeloOrganizadorId(), null));
        ConfiguracaoCertificadoEvento salva = configuracoes.findById(eventoId).orElse(null);
        c.setTemplateParticipante(templateDoEvento(e, dto.templateParticipanteId(),
                salva == null ? null : salva.getTemplateParticipante()));
        c.setTemplatePalestrante(templateDoEvento(e, dto.templatePalestranteId(),
                salva == null ? null : salva.getTemplatePalestrante()));
        c.setTemplateOrganizador(templateDoEvento(e, dto.templateOrganizadorId(),
                salva == null ? null : salva.getTemplateOrganizador()));
        c.setTextoParticipante(texto(dto.textoParticipante(), ContextoCertificado.TEXTO_PARTICIPANTE));
        c.setTextoPalestrante(texto(dto.textoPalestrante(), ContextoCertificado.TEXTO_EQUIPE));
        c.setTextoOrganizador(texto(dto.textoOrganizador(), ContextoCertificado.TEXTO_EQUIPE));
        c.setAssinaturas(assinaturas(eventoId, dto.assinaturas()));
        c.setIncluirVerso(dto.incluirVerso());
        c.setPosseMandato(dto.posseMandato());
        Pessoa exemplo = new Pessoa();
        exemplo.setNomeCompleto("Maria Aparecida Souza");
        exemplo.setCpf("12345678909");
        TipoCertificado t = tipo == null ? TipoCertificado.PARTICIPANTE : tipo;
        String funcao = switch (t) {
            case PARTICIPANTE -> null;
            case PALESTRANTE -> "palestrante";
            case ORGANIZADOR -> "organizadora";
            case OUTRO -> "mediadora";
        };
        ContextoCertificado.Posse posse = termoPosse(c) && t == TipoCertificado.PARTICIPANTE
                ? new ContextoCertificado.Posse("Comissão da Criança e Adolescente", "membro(a)", c.getPosseMandato())
                : new ContextoCertificado.Posse("", "", c.getPosseMandato());
        var dados = new ContextoCertificado.Dados(e, exemplo, t, funcao, null, e.getCargaHorariaTotal(),
                "8F2K-91QX-7TZ3", LocalDateTime.now(), exemplo.getNomeCompleto(), posse);
        return renderizar(e, c, dados).pdf();
    }

    /**
     * Dados reais de uma inscricao do evento para a previa do editor visual (sem emitir nada): o texto e as
     * assinaturas sao os configurados no evento. Codigo de validacao de exemplo.
     */
    @Transactional(readOnly = true)
    public ContextoCertificado.Contexto contextoParaPrevia(Long eventoId, String codigoInscricao) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        InscricaoEvento i = inscricoes.findByCodigo(codigoInscricao == null ? "" : codigoInscricao.trim().toUpperCase())
                .filter(x -> x.getEvento().getId().equals(eventoId))
                .orElseThrow(() -> new NegocioException("INSCRICAO_NAO_ENCONTRADA",
                        "Não há inscrição com este código neste evento."));
        ConfiguracaoCertificadoEvento cfg = configuracoes.findById(eventoId)
                .orElseGet(() -> new ConfiguracaoCertificadoEvento(eventoId));
        Pessoa pessoa = i.getPessoa();
        // termo de posse: a primeira comissao da inscricao (a previa nao emite nada)
        var primeira = comissoesPosse.daInscricao(i.getId()).stream().findFirst();
        var posse = new ContextoCertificado.Posse(primeira.map(x -> x.getComissao().getNome()).orElse(""),
                primeira.map(x -> posses.cargo(pessoa.getId(), x.getComissao().getId())).orElse(""),
                cfg.getPosseMandato());
        var dados = new ContextoCertificado.Dados(e, pessoa, TipoCertificado.PARTICIPANTE, null, null,
                e.getCargaHorariaTotal(), "8F2K-91QX-7TZ3", LocalDateTime.now(), pessoa.getNomeCompleto().trim(),
                posse);
        String texto = Objects.requireNonNullElse(cfg.getTextoParticipante(), ContextoCertificado.TEXTO_PARTICIPANTE);
        return contexto.montar(dados, texto, cfg.getAssinaturas(), template);
    }

    // ------------------------------------------------------------------ painel

    @Transactional(readOnly = true)
    public PainelCertificadosDTO painel(Long eventoId) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        Levantamento l = levantar(e);
        boolean posse = termoPosse(configuracao(e));
        String motivo = motivoNaoEmite(e, posse);
        EmissaoCertificadosDTO emissao = emissoes.findFirstByEventoIdOrderByIdDesc(eventoId).map(this::toDTO)
                .orElse(null);
        return new PainelCertificadosDTO(l.participantes(), l.equipe(), e.getFrequenciaMinimaCertificado(),
                motivo == null, motivo, repository.contar(eventoId, StatusCertificado.VALIDO),
                repository.contar(eventoId, StatusCertificado.REVOGADO), emissao, posse);
    }

    @Transactional(readOnly = true)
    public EmissaoCertificadosDTO emissao(Long eventoId, Long emissaoId) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        EmissaoCertificados em = emissoes.findById(emissaoId).filter(x -> x.getEventoId().equals(eventoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Emissão", emissaoId));
        return toDTO(em);
    }

    record Levantamento(List<ElegivelCertificadoDTO> participantes, List<ElegivelCertificadoDTO> equipe) {
    }

    Levantamento levantar(Evento e) {
        ConfiguracaoCertificadoEvento cfg = configuracao(e);
        boolean posse = termoPosse(cfg);
        List<InscricaoEvento> confirmadas = inscricoes.listarPorStatus(e.getId(), List.of(StatusInscricao.CONFIRMADA));
        Map<Long, Integer> freq = confirmadas.isEmpty() ? Map.of()
                : presencas.frequencias(e.getId(), confirmadas.stream().map(InscricaoEvento::getId).toList());
        Map<Long, Certificado> porInscricao = new HashMap<>();
        Map<String, Certificado> porTermo = new HashMap<>();
        Map<Long, Certificado> porEquipe = new HashMap<>();
        for (Certificado c : repository.todosDoEvento(e.getId())) {
            // o valido tem preferencia; senao, o mais recente (revogado)
            if (c.getInscricao() != null && c.getPosseComissaoId() != null) {
                porTermo.merge(chaveTermo(c.getInscricao().getId(), c.getPosseComissaoId()), c,
                        CertificadoService::preferido);
            } else if (c.getInscricao() != null) {
                porInscricao.merge(c.getInscricao().getId(), c, CertificadoService::preferido);
            } else if (c.getEquipe() != null) {
                porEquipe.merge(c.getEquipe().getId(), c, CertificadoService::preferido);
            }
        }
        int minimo = e.getFrequenciaMinimaCertificado();
        List<ElegivelCertificadoDTO> participantes = new ArrayList<>();
        Map<Long, List<com.nexordem.entidade.InscricaoComissaoPosse>> comissoes = new HashMap<>();
        if (posse && !confirmadas.isEmpty()) {
            for (var x : comissoesPosse.dasInscricoes(confirmadas.stream().map(InscricaoEvento::getId).toList())) {
                comissoes.computeIfAbsent(x.getInscricao().getId(), k -> new ArrayList<>()).add(x);
            }
        }
        for (InscricaoEvento i : confirmadas) {
            int f = freq.getOrDefault(i.getId(), 0);
            Pessoa p = i.getPessoa();
            if (!posse) {
                boolean ok = f >= minimo;
                participantes.add(new ElegivelCertificadoDTO(TipoCertificado.PARTICIPANTE, i.getId(), null, p.getId(),
                        p.getNomeCompleto(), cpf(p), p.getEmail(), "participante", null, f, e.getCargaHorariaTotal(),
                        ok, ok ? null : "Frequência de " + f + "% (mínimo " + minimo + "%)",
                        resumo(porInscricao.get(i.getId())), null, null, null));
                continue;
            }
            // termo de posse: um por comissao, sem exigir frequencia (os termos sao impressos antes da posse)
            List<com.nexordem.entidade.InscricaoComissaoPosse> lista = comissoes.getOrDefault(i.getId(), List.of());
            if (lista.isEmpty()) {
                participantes.add(new ElegivelCertificadoDTO(TipoCertificado.PARTICIPANTE, i.getId(), null, p.getId(),
                        p.getNomeCompleto(), cpf(p), p.getEmail(), "participante", null, f, e.getCargaHorariaTotal(),
                        false, "Escolha a comissão da posse", null, null, null,
                        ElegivelCertificadoDTO.PENDENCIA_COMISSAO));
            }
            for (var x : lista) {
                participantes.add(new ElegivelCertificadoDTO(TipoCertificado.PARTICIPANTE, i.getId(), null, p.getId(),
                        p.getNomeCompleto(), cpf(p), p.getEmail(), "participante", null, f, e.getCargaHorariaTotal(),
                        true, null, resumo(porTermo.get(chaveTermo(i.getId(), x.getComissao().getId()))),
                        x.getComissao().getId(), x.getComissao().getNome(), null));
            }
        }
        participantes.sort(Comparator.comparing(ElegivelCertificadoDTO::nome, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(x -> x.comissaoPosse() == null ? "" : x.comissaoPosse(),
                        String.CASE_INSENSITIVE_ORDER));
        CargaEquipe carga = cfg.getCargaEquipe() == null ? CargaEquipe.SESSAO_OU_EVENTO : cfg.getCargaEquipe();
        List<ElegivelCertificadoDTO> equipe = new ArrayList<>();
        for (EquipeEvento q : equipes.listarDoEvento(e.getId())) {
            if (q.getFuncao() == FuncaoEquipe.CHECKIN) {
                continue;
            }
            Pessoa p = q.getPessoa();
            TipoCertificado tipo = ContextoCertificado.tipo(q.getFuncao());
            boolean semModelo = posse && !temModeloProprio(cfg, tipo);
            equipe.add(new ElegivelCertificadoDTO(tipo, null, q.getId(), p.getId(),
                    p.getNomeCompleto(), cpf(p), p.getEmail(),
                    ContextoCertificado.funcao(q.getFuncao(), q.getFuncaoDescricao()),
                    q.getSessao() == null ? null : q.getSessao().getTitulo(), null, cargaEquipe(e, q, carga),
                    !semModelo, semModelo ? MOTIVO_EQUIPE_SEM_MODELO : null, resumo(porEquipe.get(q.getId())), null,
                    null, semModelo ? ElegivelCertificadoDTO.PENDENCIA_MODELO_EQUIPE : null));
        }
        return new Levantamento(participantes, equipe);
    }

    private static final String MOTIVO_EQUIPE_SEM_MODELO = "Escolha um modelo para a equipe na aba Certificados:"
            + " o termo de posse é só para os empossados.";

    /** O modelo dos participantes e um termo de posse: um termo por comissao, sem exigir frequencia. */
    static boolean termoPosse(ConfiguracaoCertificadoEvento cfg) {
        return cfg != null && cfg.getTemplateParticipante() != null
                && cfg.getTemplateParticipante().getCategoria() == com.nexordem.enumerator.CategoriaCertificado.POSSE;
    }

    /** A equipe tem modelo do proprio tipo (senao cairia no dos participantes). */
    private static boolean temModeloProprio(ConfiguracaoCertificadoEvento cfg, TipoCertificado tipo) {
        return switch (tipo) {
            case PARTICIPANTE -> true;
            case PALESTRANTE -> cfg.getTemplatePalestrante() != null || cfg.getModeloPalestrante() != null;
            case ORGANIZADOR, OUTRO -> cfg.getTemplateOrganizador() != null || cfg.getModeloOrganizador() != null;
        };
    }

    private ConfiguracaoCertificadoEvento configuracao(Evento e) {
        return configuracoes.findById(e.getId()).orElseGet(() -> new ConfiguracaoCertificadoEvento(e.getId()));
    }

    private static String chaveTermo(Long inscricaoId, Long comissaoId) {
        return inscricaoId + ":" + comissaoId;
    }

    private static Certificado preferido(Certificado a, Certificado b) {
        if (a.getStatus() == StatusCertificado.VALIDO) {
            return a;
        }
        if (b.getStatus() == StatusCertificado.VALIDO) {
            return b;
        }
        return a.getId() > b.getId() ? a : b;
    }

    static String motivoNaoEmite(Evento e) {
        return motivoNaoEmite(e, false);
    }

    /**
     * Nulo quando pode emitir; senao, o motivo. Termo de posse: liberado desde a publicacao (os termos sao impressos
     * antes da posse).
     */
    static String motivoNaoEmite(Evento e, boolean posse) {
        if (e.getStatus() == StatusEvento.RASCUNHO) {
            return "O evento ainda não foi publicado.";
        }
        if (e.getStatus() == StatusEvento.CANCELADO) {
            return "O evento foi cancelado.";
        }
        if (!posse && LocalDateTime.now().isBefore(e.getDataInicio())) {
            return "Os certificados podem ser emitidos a partir do início do evento.";
        }
        return null;
    }

    // ------------------------------------------------------------------ emissao

    /** Grava a emissao em lote; o processamento comeca depois do commit (em segundo plano). */
    @Transactional
    public EmissaoCertificadosDTO emitir(Long eventoId, EmitirCertificadosDTO dto) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        String motivo = motivoNaoEmite(e, termoPosse(configuracao(e)));
        if (motivo != null) {
            throw new NegocioException("CERTIFICADO_INDISPONIVEL", motivo);
        }
        Levantamento l = levantar(e);
        Set<Long> insc = dto.inscricaoIds() == null ? Set.of() : new HashSet<>(dto.inscricaoIds());
        Set<Long> eq = dto.equipeIds() == null ? Set.of() : new HashSet<>(dto.equipeIds());
        Set<String> termos = new HashSet<>();
        if (dto.termos() != null) {
            dto.termos().forEach(t -> termos.add(chaveTermo(t.inscricaoId(), t.comissaoId())));
        }
        List<Alvo> alvos = new ArrayList<>();
        for (ElegivelCertificadoDTO x : l.participantes()) {
            boolean escolhido = dto.todosElegiveis() || insc.contains(x.inscricaoId())
                    || (x.comissaoPosseId() != null && termos.contains(chaveTermo(x.inscricaoId(), x.comissaoPosseId())));
            if (x.elegivel() && semValido(x) && escolhido) {
                alvos.add(new Alvo(x.inscricaoId(), null, x.comissaoPosseId()));
            }
        }
        for (ElegivelCertificadoDTO x : l.equipe()) {
            if (x.elegivel() && semValido(x) && (dto.todosElegiveis() || eq.contains(x.equipeId()))) {
                alvos.add(new Alvo(null, x.equipeId()));
            }
        }
        if (alvos.isEmpty()) {
            throw new NegocioException("NADA_A_EMITIR",
                    "Não há certificados a emitir: as pessoas escolhidas já têm certificado ou não têm direito.");
        }
        return toDTO(iniciar(eventoId, alvos, dto.enviarEmail(), UsuarioLogadoUtil.getUsuarioLogado().getId()));
    }

    private static boolean semValido(ElegivelCertificadoDTO x) {
        return x.certificado() == null || x.certificado().status() != StatusCertificado.VALIDO;
    }

    private EmissaoCertificados iniciar(Long eventoId, List<Alvo> alvos, boolean enviarEmail, Long usuarioId) {
        if (emissoes.existsByEventoIdAndStatus(eventoId, StatusEmissao.PROCESSANDO)) {
            throw new NegocioException("EMISSAO_EM_ANDAMENTO",
                    "Já há uma emissão de certificados em andamento neste evento. Aguarde terminar.");
        }
        EmissaoCertificados em = new EmissaoCertificados();
        em.setEventoId(eventoId);
        em.setAlvos(json.writeValueAsString(alvos));
        em.setTotal(alvos.size());
        em.setEnviarEmail(enviarEmail);
        em.setCriadoPor(usuarioId);
        try {
            emissoes.saveAndFlush(em);
        } catch (DataIntegrityViolationException ex) {
            throw new NegocioException("EMISSAO_EM_ANDAMENTO",
                    "Já há uma emissão de certificados em andamento neste evento. Aguarde terminar.");
        }
        publicador.publishEvent(new EventosDominio.EmissaoSolicitada(em.getId()));
        return em;
    }

    public List<Alvo> lerAlvos(String alvosJson) {
        return json.readValue(alvosJson, new TypeReference<List<Alvo>>() {
        });
    }

    /** Emissao automatica ao finalizar o evento, se configurada (com envio por e-mail). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void aoFinalizar(EventosDominio.EventoFinalizado ev) {
        Evento e = eventos.findById(ev.eventoId()).orElse(null);
        boolean auto = configuracoes.findById(ev.eventoId()).map(ConfiguracaoCertificadoEvento::isEmitirAoFinalizar)
                .orElse(false);
        if (e == null || !auto || motivoNaoEmite(e) != null
                || emissoes.existsByEventoIdAndStatus(e.getId(), StatusEmissao.PROCESSANDO)) {
            return;
        }
        boolean posse = termoPosse(configuracao(e));
        Levantamento l = levantar(e);
        List<Alvo> alvos = new ArrayList<>();
        l.participantes().stream().filter(x -> x.elegivel() && semValido(x))
                .forEach(x -> alvos.add(new Alvo(x.inscricaoId(), null, x.comissaoPosseId())));
        l.equipe().stream().filter(x -> x.elegivel() && semValido(x))
                .forEach(x -> alvos.add(new Alvo(null, x.equipeId())));
        if (!alvos.isEmpty()) {
            // termos de posse sao impressos e entregues em mao: sem e-mail automatico
            iniciar(e.getId(), alvos, !posse, ev.usuarioId());
        }
    }

    /**
     * Emite o certificado de um alvo, na propria transacao (uma falha nao desfaz os outros).
     * @return false quando ja havia certificado valido
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean emitirAlvo(Long eventoId, Alvo alvo, boolean enviarEmail, Long usuarioId) {
        Evento e = evento(eventoId);
        ConfiguracaoCertificadoEvento cfg = configuracao(e);
        String motivo = motivoNaoEmite(e, termoPosse(cfg));
        if (motivo != null) {
            throw new NegocioException("CERTIFICADO_INDISPONIVEL", motivo);
        }
        alvo = completar(cfg, alvo);
        if (jaTemValido(alvo)) {
            return false;
        }
        Certificado c = gerar(e, alvo, usuarioId);
        auditoria.registrarComo(usuarioId, ENTIDADE, c.getId(), AcaoAuditoria.CRIACAO, null, auditavel(c));
        if (enviarEmail) {
            emails.enfileirarCertificado(c, contexto.urlValidacao(c.getCodigoValidacao()), true);
        }
        return true;
    }

    /** Nome para a lista de falhas da emissao. */
    @Transactional(readOnly = true)
    public String nomeDoAlvo(Alvo alvo) {
        if (alvo.inscricaoId() != null) {
            return inscricoes.findById(alvo.inscricaoId()).map(i -> i.getPessoa().getNomeCompleto())
                    .orElse("Inscrição " + alvo.inscricaoId());
        }
        return equipes.findById(alvo.equipeId()).map(q -> q.getPessoa().getNomeCompleto())
                .orElse("Equipe " + alvo.equipeId());
    }

    @Transactional
    public CertificadoResumoDTO emitirUm(Long eventoId, Alvo alvo) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        Long usuarioId = UsuarioLogadoUtil.getUsuarioLogado().getId();
        ConfiguracaoCertificadoEvento cfg = configuracao(e);
        String motivo = motivoNaoEmite(e, termoPosse(cfg));
        if (motivo != null) {
            throw new NegocioException("CERTIFICADO_INDISPONIVEL", motivo);
        }
        alvo = completar(cfg, alvo);
        if (jaTemValido(alvo)) {
            throw new NegocioException("CERTIFICADO_JA_EMITIDO", alvo.comissaoId() != null
                    ? "Esta pessoa já tem termo de posse válido nesta comissão. Use a reemissão para gerar outra versão."
                    : "Esta pessoa já tem certificado válido. Use a reemissão para gerar outra versão.");
        }
        Certificado c = gerar(e, alvo, usuarioId);
        auditoria.registrar(ENTIDADE, c.getId(), AcaoAuditoria.CRIACAO, null, auditavel(c));
        return resumo(c);
    }

    /**
     * Termo de posse pedido sem comissao (emissao individual): usa a unica comissao da inscricao; com nenhuma ou
     * varias, pede para escolher.
     */
    private Alvo completar(ConfiguracaoCertificadoEvento cfg, Alvo alvo) {
        if (!termoPosse(cfg) || alvo.inscricaoId() == null || alvo.comissaoId() != null) {
            return alvo;
        }
        var lista = comissoesPosse.daInscricao(alvo.inscricaoId());
        if (lista.size() != 1) {
            throw new NegocioException("ESCOLHA_A_COMISSAO", lista.isEmpty()
                    ? "Escolha a comissão da posse na ficha da inscrição antes de emitir o termo."
                    : "A pessoa toma posse em " + lista.size() + " comissões: escolha de qual é o termo.");
        }
        return new Alvo(alvo.inscricaoId(), null, lista.get(0).getComissao().getId());
    }

    private boolean jaTemValido(Alvo alvo) {
        if (alvo.inscricaoId() == null) {
            return repository.findByEquipeIdAndStatus(alvo.equipeId(), StatusCertificado.VALIDO).isPresent();
        }
        return alvo.comissaoId() != null
                ? repository.existsByInscricaoIdAndPosseComissaoIdAndStatus(alvo.inscricaoId(), alvo.comissaoId(),
                        StatusCertificado.VALIDO)
                : repository.existsByInscricaoIdAndPosseComissaoIdIsNullAndStatus(alvo.inscricaoId(),
                        StatusCertificado.VALIDO);
    }

    /** Gera nova versao com os dados atuais (ex.: nome corrigido); a anterior fica substituida. */
    @Transactional
    public CertificadoResumoDTO reemitir(Long eventoId, Long certificadoId) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        Certificado antigo = certificadoDoEvento(eventoId, certificadoId);
        if (antigo.getStatus() != StatusCertificado.VALIDO) {
            throw new NegocioException("CERTIFICADO_NAO_VALIDO", "Só é possível reemitir um certificado válido.");
        }
        Alvo alvo;
        if (antigo.getInscricao() != null) {
            alvo = new Alvo(antigo.getInscricao().getId(), null, antigo.getPosseComissaoId());
        } else if (antigo.getEquipe() != null) {
            alvo = new Alvo(null, antigo.getEquipe().getId());
        } else {
            throw new NegocioException("CERTIFICADO_SEM_ORIGEM",
                    "A pessoa não está mais na equipe do evento; não é possível reemitir.");
        }
        Map<String, Object> antes = auditavel(antigo);
        antigo.setStatus(StatusCertificado.SUBSTITUIDO);
        repository.saveAndFlush(antigo);
        Certificado novo = gerar(e, alvo, UsuarioLogadoUtil.getUsuarioLogado().getId());
        antigo.setSubstituidoPor(novo);
        repository.save(antigo);
        auditoria.registrar(ENTIDADE, antigo.getId(), AcaoAuditoria.EDICAO, antes, auditavel(antigo));
        auditoria.registrar(ENTIDADE, novo.getId(), AcaoAuditoria.CRIACAO, null, auditavel(novo));
        return resumo(novo);
    }

    /**
     * Termo de posse: revoga os termos validos de quem nao tem presenca registrada no evento (os termos sao
     * impressos antes; a presenca e marcada no check-in de quem compareceu e recebeu o termo).
     */
    @Transactional
    public com.nexordem.dto.RevogacaoAusentesDTO revogarAusentes(Long eventoId) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        if (!termoPosse(configuracao(e))) {
            throw new NegocioException("SO_TERMO_DE_POSSE",
                    "Só vale para eventos de posse (modelo de participante da categoria Termo de posse).");
        }
        if (LocalDateTime.now().isBefore(e.getDataInicio())) {
            throw new NegocioException("POSSE_NAO_ACONTECEU",
                    "A posse ainda não aconteceu. Registre as presenças no check-in e revogue depois.");
        }
        List<Certificado> termos = repository.doEvento(eventoId, StatusCertificado.VALIDO).stream()
                .filter(c -> c.getPosseComissaoId() != null && c.getInscricao() != null).toList();
        if (termos.isEmpty()) {
            return new com.nexordem.dto.RevogacaoAusentesDTO(0, 0);
        }
        Map<Long, Integer> freq = presencas.frequencias(eventoId,
                termos.stream().map(c -> c.getInscricao().getId()).distinct().toList());
        int revogados = 0;
        LocalDateTime agora = LocalDateTime.now();
        for (Certificado c : termos) {
            if (freq.getOrDefault(c.getInscricao().getId(), 0) > 0) {
                continue;
            }
            Map<String, Object> antes = auditavel(c);
            c.setStatus(StatusCertificado.REVOGADO);
            c.setMotivoRevogacao(MOTIVO_AUSENTE);
            c.setRevogadoEm(agora);
            repository.save(c);
            auditoria.registrar(ENTIDADE, c.getId(), AcaoAuditoria.INATIVACAO, antes, auditavel(c));
            revogados++;
        }
        repository.flush();
        return new com.nexordem.dto.RevogacaoAusentesDTO(revogados, termos.size() - revogados);
    }

    @Transactional
    public CertificadoResumoDTO revogar(Long eventoId, Long certificadoId, String motivo) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        Certificado c = certificadoDoEvento(eventoId, certificadoId);
        if (c.getStatus() != StatusCertificado.VALIDO) {
            throw new NegocioException("CERTIFICADO_NAO_VALIDO", "Este certificado já não está válido.");
        }
        Map<String, Object> antes = auditavel(c);
        c.setStatus(StatusCertificado.REVOGADO);
        c.setMotivoRevogacao(motivo.trim());
        c.setRevogadoEm(LocalDateTime.now());
        repository.saveAndFlush(c);
        auditoria.registrar(ENTIDADE, c.getId(), AcaoAuditoria.INATIVACAO, antes, auditavel(c));
        return resumo(c);
    }

    private Certificado gerar(Evento e, Alvo alvo, Long usuarioId) {
        ConfiguracaoCertificadoEvento cfg = configuracoes.findById(e.getId())
                .orElseGet(() -> new ConfiguracaoCertificadoEvento(e.getId()));
        Pessoa pessoa;
        InscricaoEvento inscricao = null;
        EquipeEvento equipe = null;
        TipoCertificado tipo;
        String funcao = null;
        SessaoEvento sessao = null;
        int carga;
        long anteriores;
        com.nexordem.entidade.Comissao comissaoPosse = null;
        ContextoCertificado.Posse posse = new ContextoCertificado.Posse("", "", cfg.getPosseMandato());
        if (alvo.inscricaoId() != null) {
            inscricao = inscricoes.findById(alvo.inscricaoId()).filter(i -> i.getEvento().getId().equals(e.getId()))
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Inscrição", alvo.inscricaoId()));
            if (inscricao.getStatus() != StatusInscricao.CONFIRMADA) {
                throw new NegocioException("CERTIFICADO_SEM_DIREITO", "A inscrição não está confirmada.");
            }
            pessoa = inscricao.getPessoa();
            tipo = TipoCertificado.PARTICIPANTE;
            carga = e.getCargaHorariaTotal();
            if (termoPosse(cfg)) {
                // termo de posse: sem frequencia minima; a comissao tem de estar na inscricao
                if (alvo.comissaoId() == null || !comissoesPosse.existsByInscricaoIdAndComissaoId(inscricao.getId(),
                        alvo.comissaoId())) {
                    throw new NegocioException("ESCOLHA_A_COMISSAO",
                            "Esta comissão não está na inscrição: escolha a comissão da posse na ficha da inscrição.");
                }
                comissaoPosse = posses.daUnidadeDoEvento(e, alvo.comissaoId());
                posse = new ContextoCertificado.Posse(comissaoPosse.getNome(),
                        posses.cargo(pessoa.getId(), comissaoPosse.getId()), cfg.getPosseMandato());
                anteriores = repository.countByInscricaoIdAndPosseComissaoId(inscricao.getId(), comissaoPosse.getId());
            } else {
                int f = presencas.frequencias(e.getId(), List.of(inscricao.getId())).getOrDefault(inscricao.getId(),
                        0);
                if (f < e.getFrequenciaMinimaCertificado()) {
                    throw new NegocioException("CERTIFICADO_SEM_DIREITO", "Frequência de " + f + "% (mínimo "
                            + e.getFrequenciaMinimaCertificado() + "%).");
                }
                anteriores = repository.countByInscricaoIdAndPosseComissaoIdIsNull(inscricao.getId());
            }
        } else {
            equipe = equipes.findById(alvo.equipeId()).filter(q -> q.getEvento().getId().equals(e.getId()))
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Integrante da equipe", alvo.equipeId()));
            if (equipe.getFuncao() == FuncaoEquipe.CHECKIN) {
                throw new NegocioException("CERTIFICADO_SEM_DIREITO", "A equipe de check-in não recebe certificado.");
            }
            pessoa = equipe.getPessoa();
            tipo = ContextoCertificado.tipo(equipe.getFuncao());
            if (termoPosse(cfg) && !temModeloProprio(cfg, tipo)) {
                throw new NegocioException("CERTIFICADO_SEM_MODELO", MOTIVO_EQUIPE_SEM_MODELO);
            }
            funcao = ContextoCertificado.funcao(equipe.getFuncao(), equipe.getFuncaoDescricao());
            sessao = equipe.getSessao();
            carga = cargaEquipe(e, equipe, cfg.getCargaEquipe());
            anteriores = repository.countByEquipeId(equipe.getId());
        }
        String codigo = novoCodigo();
        LocalDateTime agora = LocalDateTime.now();
        String nome = pessoa.getNomeCompleto().trim();
        var dados = new ContextoCertificado.Dados(e, pessoa, tipo, funcao, sessao, carga, codigo, agora, nome, posse);
        Renderizado r = renderizar(e, cfg, dados);
        byte[] pdf = r.pdf();
        Arquivo arquivo = arquivos.gravar(pdf, "certificado-" + codigo + ".pdf", TipoUpload.PDF, false);

        Certificado c = new Certificado();
        c.setEvento(e);
        c.setPessoa(pessoa);
        c.setInscricao(inscricao);
        c.setEquipe(equipe);
        c.setTipo(tipo);
        c.setFuncao(funcao == null ? null : (funcao.length() > 100 ? funcao.substring(0, 100) : funcao));
        c.setCodigoValidacao(codigo);
        c.setCargaHoraria(carga);
        c.setNomeImpresso(nome.length() > 200 ? nome.substring(0, 200) : nome);
        c.setArquivo(arquivo);
        c.setHashArquivo(arquivo.getHashSha256());
        c.setTemplateVersaoId(r.templateVersaoId());
        if (comissaoPosse != null) {
            c.setPosseComissaoId(comissaoPosse.getId());
            String n = comissaoPosse.getNome().trim();
            c.setPosseComissaoNome(n.length() > 200 ? n.substring(0, 200) : n);
        }
        c.setVersao((int) anteriores + 1);
        c.setEmitidoEm(agora);
        c.setEmitidoPor(usuarioId);
        return repository.saveAndFlush(c);
    }

    /** PDF e, quando saiu de um template do editor visual, a versao usada. */
    private record Renderizado(byte[] pdf, Long templateVersaoId) {
    }

    /**
     * Escolhe o layout do tipo: template do tipo, senao modelo antigo do tipo, senao o dos participantes (template e
     * depois modelo antigo), senao o primeiro modelo antigo ativo da unidade.
     */
    private Renderizado renderizar(Evento e, ConfiguracaoCertificadoEvento cfg, ContextoCertificado.Dados dados) {
        CertificadoTemplate t = switch (dados.tipo()) {
            case PARTICIPANTE -> null;
            case PALESTRANTE -> cfg.getTemplatePalestrante();
            case ORGANIZADOR, OUTRO -> cfg.getTemplateOrganizador();
        };
        ModeloCertificado m = switch (dados.tipo()) {
            case PARTICIPANTE -> null;
            case PALESTRANTE -> cfg.getModeloPalestrante();
            case ORGANIZADOR, OUTRO -> cfg.getModeloOrganizador();
        };
        if (t == null && m == null) {
            t = cfg.getTemplateParticipante();
            m = t == null ? cfg.getModeloParticipante() : null;
        }
        String texto = switch (dados.tipo()) {
            case PARTICIPANTE -> Objects.requireNonNullElse(cfg.getTextoParticipante(),
                    ContextoCertificado.TEXTO_PARTICIPANTE);
            case PALESTRANTE -> Objects.requireNonNullElse(cfg.getTextoPalestrante(), ContextoCertificado.TEXTO_EQUIPE);
            case ORGANIZADOR, OUTRO -> Objects.requireNonNullElse(cfg.getTextoOrganizador(),
                    ContextoCertificado.TEXTO_EQUIPE);
        };
        var ctx = contexto.montar(dados, texto, cfg.getAssinaturas(), template);
        if (t != null) {
            var r = emissorDesign.gerar(t, ctx, e.getId(), cfg.isIncluirVerso());
            return new Renderizado(r.pdf(), r.versaoId());
        }
        if (m == null) {
            m = modelos.ativosPara(e.getUnidade().getId()).stream().findFirst()
                    .orElseThrow(() -> new NegocioException("SEM_MODELO_CERTIFICADO",
                            "Não há modelo de certificado ativo para esta unidade."));
        }
        return new Renderizado(gerador.gerar(gerador.de(m), ctx, cfg.isIncluirVerso()), null);
    }

    private static int cargaEquipe(Evento e, EquipeEvento q, CargaEquipe carga) {
        if (carga == CargaEquipe.SESSAO_OU_EVENTO && q.getSessao() != null && q.getSessao().getCargaHoraria() > 0) {
            return q.getSessao().getCargaHoraria();
        }
        return e.getCargaHorariaTotal();
    }

    private String novoCodigo() {
        for (int t = 0; t < 10; t++) {
            StringBuilder sb = new StringBuilder(14);
            for (int i = 0; i < 12; i++) {
                if (i > 0 && i % 4 == 0) {
                    sb.append('-');
                }
                sb.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
            }
            String c = sb.toString();
            if (!repository.existsByCodigoValidacao(c)) {
                return c;
            }
        }
        throw new IllegalStateException("Não foi possível gerar um código de validação único");
    }

    // ------------------------------------------------------------------ download e e-mail

    @Transactional(readOnly = true)
    public Pdf pdf(Long eventoId, Long certificadoId) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        return conteudo(certificadoDoEvento(eventoId, certificadoId));
    }

    /** Arquivos dos certificados validos do evento, para o ZIP. */
    public record ItemZip(String nome, Arquivo arquivo) {
    }

    @Transactional(readOnly = true)
    public List<ItemZip> itensZip(Long eventoId) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        List<Certificado> lista = repository.doEvento(eventoId, StatusCertificado.VALIDO);
        if (lista.isEmpty()) {
            throw new NegocioException("SEM_CERTIFICADOS", "Nenhum certificado válido emitido neste evento.");
        }
        Set<String> usados = new HashSet<>();
        List<ItemZip> r = new ArrayList<>();
        for (Certificado c : lista) {
            String base = arquivoSeguro(c.getNomeImpresso())
                    + (c.getPosseComissaoNome() == null ? "" : " - " + arquivoSeguro(c.getPosseComissaoNome()))
                    + " - " + c.getCodigoValidacao();
            String nome = base + ".pdf";
            for (int n = 2; !usados.add(nome); n++) {
                nome = base + " (" + n + ").pdf";
            }
            r.add(new ItemZip(nome, (Arquivo) org.hibernate.Hibernate.unproxy(c.getArquivo())));
        }
        return r;
    }

    public void escreverZip(List<ItemZip> itens, OutputStream saida) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(saida)) {
            for (ItemZip i : itens) {
                zip.putNextEntry(new ZipEntry(i.nome()));
                zip.write(arquivos.conteudo(i.arquivo()));
                zip.closeEntry();
            }
        }
    }

    @Transactional
    public ResultadoEnvioCertificadosDTO enviar(Long eventoId, EnviarCertificadosDTO dto) {
        Evento e = evento(eventoId);
        acesso.exigirOrganizacao(e);
        List<Certificado> lista;
        if (dto.todosNaoEnviados()) {
            lista = repository.doEvento(eventoId, StatusCertificado.VALIDO).stream()
                    .filter(c -> c.getEnviadoPorEmailEm() == null).toList();
        } else if (dto.certificadoIds() != null && !dto.certificadoIds().isEmpty()) {
            lista = repository.porIds(eventoId, dto.certificadoIds()).stream()
                    .filter(c -> c.getStatus() == StatusCertificado.VALIDO).toList();
        } else {
            lista = List.of();
        }
        if (lista.isEmpty()) {
            throw new NegocioException("NADA_A_ENVIAR", "Nenhum certificado válido para enviar.");
        }
        int ok = 0;
        int sem = 0;
        for (Certificado c : lista) {
            if (emails.enfileirarCertificado(c, contexto.urlValidacao(c.getCodigoValidacao()))) {
                ok++;
            } else {
                sem++;
            }
        }
        auditoria.registrar("EnvioCertificado", eventoId, AcaoAuditoria.ENVIO, null, Map.of("enfileirados", ok,
                "semEmail", sem, "certificados", lista.stream().map(Certificado::getId).toList()));
        return new ResultadoEnvioCertificadosDTO(ok, sem);
    }

    // ------------------------------------------------------------------ publico

    @Transactional(readOnly = true)
    public ValidacaoCertificadoDTO validar(String codigo) {
        String cod = codigo == null ? "" : codigo.trim().toUpperCase();
        Certificado c = repository.porCodigo(cod)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Certificado", cod));
        Evento e = c.getEvento();
        boolean termo = c.getPosseComissaoNome() != null;
        return new ValidacaoCertificadoDTO(c.getCodigoValidacao(), c.getStatus(), c.getNomeImpresso(),
                termo ? TERMO_DE_POSSE : ContextoCertificado.nomeTipo(c.getTipo()), termo ? null : c.getFuncao(),
                e.getTitulo(),
                ContextoCertificado.periodo(e.getDataInicio().toLocalDate(), e.getDataFim().toLocalDate()),
                ContextoCertificado.descricaoUnidade(e.getUnidade()),
                termo ? null : ContextoEmail.cargaHoraria(c.getCargaHoraria()), c.getEmitidoEm(),
                c.getMotivoRevogacao(), c.getRevogadoEm(), c.getHashArquivo(), e.getUnidade().getId(),
                termo ? TERMO_DE_POSSE : "Certificado", c.getPosseComissaoNome());
    }

    /** Certificados validos de quem se identificou com o codigo da inscricao + CPF. */
    @Transactional(readOnly = true)
    public List<CertificadoParticipanteDTO> doParticipante(ConsultaInscricaoDTO dto) {
        InscricaoEvento i = inscricaoPublica.localizar(dto);
        return repository.validosDaPessoa(i.getEvento().getId(), i.getPessoa().getId()).stream()
                .map(c -> c.getPosseComissaoNome() != null
                        ? new CertificadoParticipanteDTO(c.getCodigoValidacao(), TERMO_DE_POSSE,
                                c.getPosseComissaoNome(), i.getEvento().getTitulo(), null, c.getEmitidoEm())
                        : new CertificadoParticipanteDTO(c.getCodigoValidacao(),
                                ContextoCertificado.nomeTipo(c.getTipo()), c.getFuncao(), i.getEvento().getTitulo(),
                                ContextoEmail.cargaHoraria(c.getCargaHoraria()), c.getEmitidoEm()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Pdf pdfDoParticipante(ConsultaInscricaoDTO dto, String codigo) {
        InscricaoEvento i = inscricaoPublica.localizar(dto);
        Certificado c = repository.validosDaPessoa(i.getEvento().getId(), i.getPessoa().getId()).stream()
                .filter(x -> x.getCodigoValidacao().equalsIgnoreCase(codigo == null ? "" : codigo.trim()))
                .findFirst().orElseThrow(() -> new RecursoNaoEncontradoException("Certificado", codigo));
        return conteudo(c);
    }

    // ------------------------------------------------------------------ apoio

    private Pdf conteudo(Certificado c) {
        return new Pdf("certificado-" + c.getCodigoValidacao() + ".pdf",
                arquivos.conteudo(arquivos.buscar(c.getArquivo().getId())));
    }

    private Evento evento(Long id) {
        return eventos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Evento", id));
    }

    private Certificado certificadoDoEvento(Long eventoId, Long id) {
        return repository.findById(id).filter(c -> c.getEvento().getId().equals(eventoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Certificado", id));
    }

    /** Modelo ativo da unidade do evento (ou do sistema). Mantem o atual mesmo se foi desativado depois. */
    private ModeloCertificado modeloDoEvento(Evento e, Long id, ModeloCertificado atual) {
        if (id == null) {
            return null;
        }
        if (atual != null && id.equals(atual.getId())) {
            return atual;
        }
        return modelos.ativosPara(e.getUnidade().getId()).stream().filter(m -> m.getId().equals(id)).findFirst()
                .orElseThrow(() -> new NegocioException("MODELO_INVALIDO",
                        "Modelo de certificado não encontrado ou inativo para esta unidade."));
    }

    /**
     * Template do editor visual que o evento pode usar: ativo, do sistema ou da unidade do evento, ou a
     * personalizacao deste evento. Mantem o atual mesmo se foi desativado depois.
     */
    private CertificadoTemplate templateDoEvento(Evento e, Long id, CertificadoTemplate atual) {
        if (id == null) {
            return null;
        }
        if (atual != null && id.equals(atual.getId())) {
            return atual;
        }
        return templates.findById(id)
                .filter(t -> t.isAtivo() && t.getArquivadoEm() == null)
                .filter(t -> t.getUnidade() == null ? t.visivelPara(empresaDaUnidade.id(e.getUnidade().getId()))
                        : t.getUnidade().getId().equals(e.getUnidade().getId()))
                .filter(t -> t.getEventoId() == null || t.getEventoId().equals(e.getId()))
                .orElseThrow(() -> new NegocioException("TEMPLATE_INVALIDO",
                        "Modelo de certificado não encontrado ou inativo para este evento."));
    }

    /** Texto igual ao padrao (ou vazio) fica nulo, para acompanhar o padrao do sistema. */
    private String texto(String valor, String padrao) {
        if (valor == null || valor.isBlank() || valor.trim().equals(padrao)) {
            return null;
        }
        template.validar(valor);
        variaveis.validar(com.nexordem.variaveis.ContextoVariaveis.CERTIFICADO, null, valor);
        return valor.trim();
    }

    private String assinaturas(Long eventoId, List<ConfiguracaoCertificadoDTO.Assinatura> lista) {
        if (lista == null || lista.isEmpty()) {
            return null;
        }
        List<Map<String, Object>> r = new ArrayList<>();
        for (ConfiguracaoCertificadoDTO.Assinatura a : lista) {
            if (a.arquivoId() != null) {
                Arquivo arq = arquivos.buscar(a.arquivoId());
                // so imagens enviadas como assinatura deste evento
                if (!arq.getNomeOriginal().equals(PREFIXO_ASSINATURA + eventoId + ".png")) {
                    throw new NegocioException("ASSINATURA_INVALIDA", "Imagem de assinatura inválida.");
                }
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("nome", a.nome().trim());
            m.put("cargo", a.cargo() == null ? "" : a.cargo().trim());
            m.put("arquivoId", a.arquivoId() == null ? null : a.arquivoId().toString());
            r.add(m);
        }
        return json.writeValueAsString(r);
    }

    private ConfiguracaoCertificadoDTO toDTO(ConfiguracaoCertificadoEvento c) {
        List<ConfiguracaoCertificadoDTO.Assinatura> ass = contexto.lerAssinaturas(c.getAssinaturas()).stream()
                .map(a -> new ConfiguracaoCertificadoDTO.Assinatura(a.nome(), a.cargo(), a.arquivoId())).toList();
        return new ConfiguracaoCertificadoDTO(id(c.getModeloParticipante()), id(c.getModeloPalestrante()),
                id(c.getModeloOrganizador()),
                Objects.requireNonNullElse(c.getTextoParticipante(), ContextoCertificado.TEXTO_PARTICIPANTE),
                Objects.requireNonNullElse(c.getTextoPalestrante(), ContextoCertificado.TEXTO_EQUIPE),
                Objects.requireNonNullElse(c.getTextoOrganizador(), ContextoCertificado.TEXTO_EQUIPE), ass,
                c.isIncluirVerso(), c.getCargaEquipe(), c.isEmitirAoFinalizar(), id(c.getTemplateParticipante()),
                id(c.getTemplatePalestrante()), id(c.getTemplateOrganizador()), c.getPosseMandato());
    }

    private static Long id(ModeloCertificado m) {
        return m == null ? null : m.getId();
    }

    private static Long id(CertificadoTemplate t) {
        return t == null ? null : t.getId();
    }

    EmissaoCertificadosDTO toDTO(EmissaoCertificados e) {
        List<EmissaoCertificadosDTO.Erro> erros = e.getErros() == null ? List.of()
                : json.readValue(e.getErros(), new TypeReference<List<EmissaoCertificadosDTO.Erro>>() {
                });
        return new EmissaoCertificadosDTO(e.getId(), e.getStatus(), e.getTotal(), e.getProcessados(),
                e.getEmitidos(), e.getFalhas(), erros, e.isEnviarEmail(), e.getCriadoEm(), e.getConcluidaEm());
    }

    private static CertificadoResumoDTO resumo(Certificado c) {
        return c == null ? null
                : new CertificadoResumoDTO(c.getId(), c.getCodigoValidacao(), c.getStatus(), c.getVersao(),
                        c.getCargaHoraria(), c.getEmitidoEm(), c.getEnviadoPorEmailEm(), c.getMotivoRevogacao());
    }

    private static Map<String, Object> auditavel(Certificado c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("codigo", c.getCodigoValidacao());
        m.put("nome", c.getNomeImpresso());
        m.put("tipo", c.getTipo());
        m.put("funcao", c.getFuncao());
        m.put("cargaHoraria", c.getCargaHoraria());
        m.put("comissaoPosse", c.getPosseComissaoNome());
        m.put("versao", c.getVersao());
        m.put("status", c.getStatus());
        m.put("motivoRevogacao", c.getMotivoRevogacao());
        m.put("hash", c.getHashArquivo());
        return m;
    }

    private static String cpf(Pessoa p) {
        return p.getCpf() == null ? null : CpfUtils.mascarar(p.getCpf());
    }

    private static String arquivoSeguro(String nome) {
        String n = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        n = n.replaceAll("[^A-Za-z0-9 .-]", "").trim();
        return n.isEmpty() ? "certificado" : (n.length() > 80 ? n.substring(0, 80) : n);
    }
}
