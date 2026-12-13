package com.nexordem.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.certificado.design.ConteudoDesign;
import com.nexordem.certificado.design.ValidadorDesign;
import com.nexordem.dto.CertificadoTemplateDTO;
import com.nexordem.dto.CertificadoTemplateDuplicarDTO;
import com.nexordem.dto.CertificadoTemplateRequestDTO;
import com.nexordem.dto.CertificadoTemplateVersaoDTO;
import com.nexordem.entidade.CertificadoTemplate;
import com.nexordem.entidade.CertificadoTemplateVersao;
import com.nexordem.entidade.ConfiguracaoCertificadoEvento;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.CategoriaCertificado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.enumerator.TipoCertificado;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.enumerator.ModoEdicao;
import com.nexordem.repository.CertificadoTemplateRepository;
import com.nexordem.repository.CertificadoTemplateVersaoRepository;
import com.nexordem.repository.FonteEnviadaRepository;
import com.nexordem.security.EscopoUnidadeService;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Templates de certificado do editor visual: galeria, criar, abrir e salvar (cada salvamento e uma versao
 * imutavel), restaurar versao, duplicar, ativar/desativar, excluir e miniatura. Os de fabrica nao mudam pela tela:
 * duplica-se para alterar.
 */
@Service
@RequiredArgsConstructor
public class CertificadoTemplateService {

    private static final String ENTIDADE = "CertificadoTemplate";

    private final CertificadoTemplateRepository repository;
    private final CertificadoTemplateVersaoRepository versoes;
    private final FonteEnviadaRepository fontes;
    private final ModeloCertificadoService modelos;
    private final EscopoUnidadeService escopo;
    private final AuditoriaService auditoria;
    private final ArquivoService arquivos;
    private final DesignCertificadoService designs;
    private final ObjectMapper json;
    private final com.nexordem.repository.EventoRepository eventos;
    private final com.nexordem.security.EventoAcessoService acessoEvento;
    private final com.nexordem.repository.ConfiguracaoCertificadoEventoRepository configuracoes;

    @Transactional(readOnly = true)
    public List<CertificadoTemplateDTO> listar() {
        modelos.exigirEditorCertificados();
        List<CertificadoTemplate> lista = repository.visiveis(escopo.exigirEmpresaId(), escopo.idsPermitidos());
        return lista.stream().filter(t -> t.getArquivadoEm() == null).map(t -> toDTO(t, false)).toList();
    }

    @Transactional(readOnly = true)
    public CertificadoTemplateDTO buscar(Long id) {
        return toDTO(carregar(id), true);
    }

    @Transactional
    public CertificadoTemplateDTO criar(CertificadoTemplateRequestDTO dto) {
        modelos.exigirEditorCertificados();
        Unidade u = modelos.unidadeEditavel(dto.unidadeId());
        String design = validar(dto.design(), u);
        CertificadoTemplate t = new CertificadoTemplate();
        t.setEmpresaId(escopo.exigirEmpresaId());
        t.setUnidade(u);
        preencher(t, dto, design);
        t.setCriadoPor(usuarioId());
        t.setAtualizadoPor(usuarioId());
        repository.saveAndFlush(t);
        novaVersao(t, design);
        auditoria.registrar(ENTIDADE, t.getId(), AcaoAuditoria.CRIACAO, null, resumo(t));
        return toDTO(t, true);
    }

    /** Salva uma versao nova do design (e nome/descricao). */
    @Transactional
    public CertificadoTemplateDTO salvar(Long id, CertificadoTemplateRequestDTO dto) {
        CertificadoTemplate t = carregar(id);
        exigirAlteravel(t);
        Map<String, Object> antes = resumo(t);
        String design = validar(dto.design(), t.getUnidade());
        if (layoutTravado(t)) {
            ConteudoDesign.exigirSoTextosEditaveis(json.readTree(t.getDesignJson()), json.readTree(design));
        }
        preencher(t, dto, design);
        t.setVersaoAtual(t.getVersaoAtual() + 1);
        t.setAtualizadoPor(usuarioId());
        repository.saveAndFlush(t);
        novaVersao(t, design);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, resumo(t));
        return toDTO(t, true);
    }

    /** Design de uma versao (para a previa no historico). */
    @Transactional(readOnly = true)
    public JsonNode versao(Long id, int numero) {
        carregar(id);
        return json.readTree(versoes.findByTemplateIdAndVersao(id, numero)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Versão", numero)).getDesignJson());
    }

    /** Volta o design de uma versao antiga como versao nova (o historico nao se perde). */
    @Transactional
    public CertificadoTemplateDTO restaurar(Long id, int numero) {
        CertificadoTemplate t = carregar(id);
        exigirAlteravel(t);
        CertificadoTemplateVersao v = versoes.findByTemplateIdAndVersao(id, numero)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Versão", numero));
        JsonNode design = json.readTree(v.getDesignJson());
        String validado = validar(design, t.getUnidade());
        t.setDesignJson(validado);
        t.setOrientacao(orientacao(design));
        t.setVersaoAtual(t.getVersaoAtual() + 1);
        t.setAtualizadoPor(usuarioId());
        repository.saveAndFlush(t);
        novaVersao(t, validado);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, null,
                Map.of("restauradaVersao", numero, "novaVersao", t.getVersaoAtual()));
        return toDTO(t, true);
    }

    /** Copia o template (de fabrica, de outra unidade que o usuario ve ou da propria) para uma unidade. */
    @Transactional
    public CertificadoTemplateDTO duplicar(Long id, CertificadoTemplateDuplicarDTO dto) {
        CertificadoTemplate origem = carregar(id);
        Unidade u = modelos.unidadeEditavel(dto.unidadeId());
        String design = validar(json.readTree(origem.getDesignJson()), u);
        CertificadoTemplate t = new CertificadoTemplate();
        t.setEmpresaId(escopo.exigirEmpresaId());
        t.setUnidade(u);
        t.setNome(dto.nome() == null || dto.nome().isBlank() ? origem.getNome() + " (cópia)" : dto.nome().trim());
        t.setDescricao(origem.getDescricao());
        t.setCategoria(origem.getCategoria());
        t.setOrientacao(origem.getOrientacao());
        t.setModoEdicao(origem.getModoEdicao());
        t.setDesignJson(design);
        t.setOrigemId(origem.getId());
        t.setCriadoPor(usuarioId());
        t.setAtualizadoPor(usuarioId());
        repository.saveAndFlush(t);
        novaVersao(t, design);
        Map<String, Object> depois = resumo(t);
        depois.put("duplicadoDe", origem.getId());
        auditoria.registrar(ENTIDADE, t.getId(), AcaoAuditoria.CRIACAO, null, depois);
        return toDTO(t, true);
    }

    /**
     * "Personalizar para este evento": copia o template que o tipo usa (o dos participantes, se o tipo nao tem
     * proprio) para o evento e passa o tipo a usar a copia. Copia de um modelo "so conteudo" fica com o layout travado.
     */
    @Transactional
    public CertificadoTemplateDTO personalizarParaEvento(Long eventoId, TipoCertificado tipo) {
        Evento e = eventoParaPersonalizar(eventoId);
        ConfiguracaoCertificadoEvento cfg = configuracoes.findById(eventoId)
                .orElseGet(() -> configuracoes.saveAndFlush(new ConfiguracaoCertificadoEvento(eventoId)));
        CertificadoTemplate origem = templateDoTipo(cfg, tipo);
        if (origem == null && tipo != TipoCertificado.PARTICIPANTE) {
            origem = cfg.getTemplateParticipante();
        }
        if (origem == null) {
            throw new NegocioException("SEM_TEMPLATE",
                    "Escolha um modelo do editor visual para este tipo antes de personalizar.");
        }
        if (eventoId.equals(origem.getEventoId())) {
            definirTipo(cfg, tipo, origem);
            configuracoes.save(cfg);
            return toDTO(origem, true);
        }
        String design = validar(json.readTree(origem.getDesignJson()), e.getUnidade());
        CertificadoTemplate t = new CertificadoTemplate();
        t.setEmpresaId(escopo.exigirEmpresaId());
        t.setUnidade(e.getUnidade());
        t.setEventoId(eventoId);
        String nome = origem.getNome() + " · " + e.getTitulo();
        t.setNome(nome.length() > 150 ? nome.substring(0, 150) : nome);
        t.setDescricao(origem.getDescricao());
        t.setCategoria(origem.getCategoria());
        t.setOrientacao(origem.getOrientacao());
        t.setModoEdicao(ModoEdicao.LIVRE);
        t.setDesignJson(design);
        t.setOrigemId(origem.getId());
        t.setCriadoPor(usuarioId());
        t.setAtualizadoPor(usuarioId());
        repository.saveAndFlush(t);
        novaVersao(t, design);
        Long antes = idDoTipo(cfg, tipo);
        definirTipo(cfg, tipo, t);
        configuracoes.save(cfg);
        Map<String, Object> depois = resumo(t);
        depois.put("personalizadoParaEvento", eventoId);
        depois.put("origem", origem.getId());
        auditoria.registrar(ENTIDADE, t.getId(), AcaoAuditoria.CRIACAO, null, depois);
        auditoria.registrar("ConfiguracaoCertificadoEvento", eventoId, AcaoAuditoria.EDICAO,
                mapa("template" + tipo.name(), antes), mapa("template" + tipo.name(), t.getId()));
        return toDTO(t, true);
    }

    /** "Voltar ao modelo da unidade": o tipo volta ao template de origem e a copia do evento e arquivada. */
    @Transactional
    public void voltarAoModelo(Long eventoId, TipoCertificado tipo) {
        eventoParaPersonalizar(eventoId);
        ConfiguracaoCertificadoEvento cfg = configuracoes.findById(eventoId).orElse(null);
        CertificadoTemplate atual = cfg == null ? null : templateDoTipo(cfg, tipo);
        if (atual == null || !eventoId.equals(atual.getEventoId())) {
            throw new NegocioException("SEM_PERSONALIZACAO", "Este tipo não está personalizado para o evento.");
        }
        CertificadoTemplate origem = atual.getOrigemId() == null ? null
                : repository.findById(atual.getOrigemId())
                        .filter(o -> o.isAtivo() && o.getArquivadoEm() == null && o.getEventoId() == null).orElse(null);
        definirTipo(cfg, tipo, origem);
        boolean emUso = List.of(cfg.getTemplateParticipante(), cfg.getTemplatePalestrante(),
                cfg.getTemplateOrganizador()).stream().anyMatch(x -> x != null && x.getId().equals(atual.getId()));
        configuracoes.save(cfg);
        if (!emUso) {
            atual.setArquivadoEm(java.time.LocalDateTime.now());
            atual.setAtivo(false);
            atual.setAtualizadoPor(usuarioId());
            repository.save(atual);
            auditoria.registrar(ENTIDADE, atual.getId(), AcaoAuditoria.EXCLUSAO, resumo(atual), null);
        }
        auditoria.registrar("ConfiguracaoCertificadoEvento", eventoId, AcaoAuditoria.EDICAO,
                mapa("template" + tipo.name(), atual.getId()),
                mapa("template" + tipo.name(), origem == null ? null : origem.getId()));
    }

    private Evento eventoParaPersonalizar(Long eventoId) {
        Evento e = eventos.findById(eventoId).orElseThrow(() -> new RecursoNaoEncontradoException("Evento", eventoId));
        acessoEvento.exigirGestao(e);
        modelos.exigirEditorCertificados();
        modelos.exigirEdicaoDe(e.getUnidade());
        return e;
    }

    private static CertificadoTemplate templateDoTipo(ConfiguracaoCertificadoEvento c, TipoCertificado tipo) {
        return switch (tipo) {
            case PARTICIPANTE -> c.getTemplateParticipante();
            case PALESTRANTE -> c.getTemplatePalestrante();
            case ORGANIZADOR, OUTRO -> c.getTemplateOrganizador();
        };
    }

    private static Long idDoTipo(ConfiguracaoCertificadoEvento c, TipoCertificado tipo) {
        CertificadoTemplate t = templateDoTipo(c, tipo);
        return t == null ? null : t.getId();
    }

    private static void definirTipo(ConfiguracaoCertificadoEvento c, TipoCertificado tipo, CertificadoTemplate t) {
        switch (tipo) {
            case PARTICIPANTE -> c.setTemplateParticipante(t);
            case PALESTRANTE -> c.setTemplatePalestrante(t);
            case ORGANIZADOR, OUTRO -> c.setTemplateOrganizador(t);
        }
    }

    private static Map<String, Object> mapa(String chave, Object valor) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(chave, valor);
        return m;
    }

    /** Desativado some da escolha nos eventos, mas continua na galeria (os de fabrica tambem desativam). */
    @Transactional
    public CertificadoTemplateDTO ativar(Long id, boolean ativo) {
        CertificadoTemplate t = carregar(id);
        modelos.exigirEdicaoDe(t.getUnidade());
        if (t.isAtivo() != ativo) {
            t.setAtivo(ativo);
            t.setAtualizadoPor(usuarioId());
            repository.save(t);
            auditoria.registrar(ENTIDADE, id, ativo ? AcaoAuditoria.EDICAO : AcaoAuditoria.INATIVACAO,
                    Map.of("ativo", !ativo), Map.of("ativo", ativo));
        }
        return toDTO(t, false);
    }

    /** Arquiva (some da galeria; versoes e certificados ja emitidos ficam). Os de fabrica so desativam. */
    @Transactional
    public void excluir(Long id) {
        CertificadoTemplate t = carregar(id);
        modelos.exigirEdicaoDe(t.getUnidade());
        if (t.isFabrica()) {
            throw new NegocioException("TEMPLATE_FABRICA", "Modelos do sistema não são excluídos; desative-o.");
        }
        t.setArquivadoEm(java.time.LocalDateTime.now());
        t.setAtivo(false);
        t.setAtualizadoPor(usuarioId());
        repository.save(t);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, resumo(t), null);
    }

    /**
     * Miniatura (JPEG) da primeira pagina, com os dados de exemplo. Gerada na primeira consulta de cada versao e
     * guardada como arquivo.
     */
    @Transactional
    public byte[] miniatura(Long id) {
        CertificadoTemplate t = carregar(id);
        if (t.getMiniaturaArquivoId() != null && Integer.valueOf(t.getVersaoAtual()).equals(t.getMiniaturaVersao())) {
            try {
                return arquivos.conteudo(arquivos.buscar(t.getMiniaturaArquivoId()));
            } catch (RuntimeException e) {
                // arquivo sumiu: gera de novo
            }
        }
        byte[] jpg = designs.miniatura(json.readTree(t.getDesignJson()),
                t.getUnidade() == null ? null : t.getUnidade().getId());
        var a = arquivos.gravar(jpg, "miniatura-certificado-" + t.getId() + ".jpg", TipoUpload.IMAGEM, false);
        t.setMiniaturaArquivoId(a.getId());
        t.setMiniaturaVersao(t.getVersaoAtual());
        repository.save(t);
        return jpg;
    }

    @Transactional(readOnly = true)
    public List<CertificadoTemplateVersaoDTO> versoes(Long id) {
        carregar(id);
        return versoes.findByTemplateIdOrderByVersaoDesc(id).stream()
                .map(v -> new CertificadoTemplateVersaoDTO(v.getVersao(), v.getCriadoEm(), v.getCriadoPor())).toList();
    }

    private void preencher(CertificadoTemplate t, CertificadoTemplateRequestDTO dto, String design) {
        t.setNome(dto.nome().trim());
        t.setDescricao(dto.descricao() == null || dto.descricao().isBlank() ? null : dto.descricao().trim());
        if (dto.categoria() != null) {
            t.setCategoria(dto.categoria());
        } else if (t.getCategoria() == null) {
            t.setCategoria(CategoriaCertificado.PARTICIPACAO);
        }
        if (dto.modoEdicao() != null) {
            t.setModoEdicao(dto.modoEdicao());
        } else if (t.getModoEdicao() == null) {
            t.setModoEdicao(ModoEdicao.LIVRE);
        }
        t.setOrientacao(orientacao(dto.design()));
        t.setDesignJson(design);
    }

    private static OrientacaoCertificado orientacao(JsonNode design) {
        return "RETRATO".equals(design.path("pagina").path("orientacao").asString())
                ? OrientacaoCertificado.RETRATO
                : OrientacaoCertificado.PAISAGEM;
    }

    /** Os de fabrica so mudam pelo arquivo do sistema (duplica-se para alterar). */
    private void exigirAlteravel(CertificadoTemplate t) {
        if (t.isFabrica()) {
            throw new NegocioException("TEMPLATE_FABRICA", "Modelos do sistema não mudam: duplique para alterar.");
        }
        if (t.getArquivadoEm() != null) {
            throw new NegocioException("TEMPLATE_ARQUIVADO", "Este modelo foi excluído.");
        }
        modelos.exigirEdicaoDe(t.getUnidade());
    }

    /**
     * Layout travado: copia de um evento feita de um modelo no modo "so conteudo" (o dono do modelo continua
     * podendo mudar tudo no proprio modelo).
     */
    private boolean layoutTravado(CertificadoTemplate t) {
        if (t.getEventoId() == null || t.getOrigemId() == null) {
            return false;
        }
        return repository.findById(t.getOrigemId()).map(o -> o.getModoEdicao() == ModoEdicao.CONTEUDO_APENAS)
                .orElse(false);
    }

    /** Valida (fontes do catalogo e as enviadas pela unidade) e guarda sem o que o backend preenche ao desenhar. */
    private String validar(JsonNode design, Unidade u) {
        Set<String> extras = u == null ? Set.of()
                : fontes.findByUnidadeIdAndAtivoTrueOrderByFamiliaAscPesoAscEstiloAsc(u.getId()).stream()
                        .map(f -> f.getFamilia()).collect(Collectors.toSet());
        ValidadorDesign.validar(design, extras);
        exigirArquivosAcessiveis(design);
        ObjectNode limpo = (ObjectNode) design.deepCopy();
        limpo.remove("fontes");
        for (JsonNode p : limpo.path("paginas")) {
            for (JsonNode e : p.path("elementos")) {
                ObjectNode props = (ObjectNode) e.path("props");
                props.remove(List.of("imagem", "itens", "linhas", "nome", "cargo").stream()
                        .filter(k -> !("imagem".equals(k) && "imagem".equals(e.path("tipo").asString()))).toList());
            }
        }
        String s = json.writeValueAsString(limpo);
        if (s.length() > 500_000) {
            throw new com.nexordem.exceptions.NegocioException("DESIGN_GRANDE", "O design passou do tamanho máximo.");
        }
        return s;
    }

    /** Fundos e imagens ("arquivo:uuid") so do armazenamento que o usuario pode usar (a emissao nao confere de novo). */
    private void exigirArquivosAcessiveis(JsonNode n) {
        if (n.isString()) {
            String v = n.asString();
            if (v.startsWith("arquivo:")) {
                try {
                    modelos.arquivoParaDesign(java.util.UUID.fromString(v.substring(8)));
                } catch (IllegalArgumentException e) {
                    throw new NegocioException("DESIGN_INVALIDO", "Referência de arquivo inválida no design.");
                }
            }
            return;
        }
        for (JsonNode filho : n) {
            exigirArquivosAcessiveis(filho);
        }
    }

    private void novaVersao(CertificadoTemplate t, String design) {
        CertificadoTemplateVersao v = new CertificadoTemplateVersao();
        v.setTemplateId(t.getId());
        v.setVersao(t.getVersaoAtual());
        v.setVersaoFormato(ValidadorDesign.VERSAO);
        v.setDesignJson(design);
        v.setCriadoPor(usuarioId());
        versoes.save(v);
    }

    private CertificadoTemplate carregar(Long id) {
        modelos.exigirEditorCertificados();
        CertificadoTemplate t = repository.findById(id).filter(x -> x.visivelPara(escopo.empresaId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Template de certificado", id));
        if (t.getUnidade() != null && !escopo.podeAcessar(t.getUnidade().getId())) {
            throw new RecursoNaoEncontradoException("Template de certificado", id);
        }
        return t;
    }

    private boolean podeEditar(CertificadoTemplate t) {
        if (t.isFabrica() || t.getArquivadoEm() != null) {
            return false;
        }
        try {
            modelos.exigirEdicaoDe(t.getUnidade());
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private CertificadoTemplateDTO toDTO(CertificadoTemplate t, boolean comDesign) {
        return new CertificadoTemplateDTO(t.getId(), t.getNome(), t.getDescricao(),
                t.getUnidade() == null ? null : t.getUnidade().getId(),
                t.getUnidade() == null ? null : t.getUnidade().getNome(), t.getEventoId(), t.getCategoria(),
                t.getOrientacao(), t.getModoEdicao(), t.isFabrica(), t.isAtivo(), t.getVersaoAtual(),
                t.getAtualizadoEm(), podeEditar(t), layoutTravado(t), t.getOrigemId(), t.getModeloLegadoId(),
                comDesign ? json.readTree(t.getDesignJson()) : null);
    }

    private Long usuarioId() {
        return escopo.usuarioLogado().getId();
    }

    private static Map<String, Object> resumo(CertificadoTemplate t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nome", t.getNome());
        m.put("unidade", t.getUnidade() == null ? null : t.getUnidade().getNome());
        m.put("categoria", t.getCategoria());
        m.put("orientacao", t.getOrientacao());
        m.put("versao", t.getVersaoAtual());
        m.put("tamanhoDesign", t.getDesignJson() == null ? 0 : t.getDesignJson().length());
        return m;
    }
}
