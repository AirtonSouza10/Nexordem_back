package com.nexordem.mailing.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.DuplicarTemplateDTO;
import com.nexordem.mailing.dto.TemplateDTO;
import com.nexordem.mailing.dto.TemplateRequestDTO;
import com.nexordem.mailing.dto.TemplateResumoDTO;
import com.nexordem.mailing.dto.TemplateVersaoDTO;
import com.nexordem.mailing.email.SanitizadorHtmlEmail;
import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.entidade.TemplateMailingVersao;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.mailing.enumerator.CategoriaTemplate;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.mailing.repository.TemplateMailingVersaoRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.service.ArquivoService;
import com.nexordem.service.AuditoriaService;

import com.nexordem.variaveis.ContextoVariaveis;
import com.nexordem.variaveis.VariavelRegistry;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Templates do mailing. Globais (de fabrica e os do SUPER_ADMIN) aparecem para todas as unidades; os da unidade,
 * so para ela. Gestores criam e alteram os da unidade; os de fabrica so podem ser duplicados. Cada alteracao do
 * conteudo guarda a versao anterior (as {@value #VERSOES_GUARDADAS} mais recentes).
 */
@Service
@RequiredArgsConstructor
public class TemplateService {

    static final String ENTIDADE = "MailingTemplate";
    static final int VERSOES_GUARDADAS = 20;
    static final long MINIATURA_MAXIMA = 2L * 1024 * 1024;

    private final TemplateMailingRepository repository;
    private final TemplateMailingVersaoRepository versoes;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;
    private final ArquivoService arquivos;
    private final UsuarioRepository usuarios;
    private final ObjectMapper json;
    private final VariavelRegistry variaveis;

    @Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    @Transactional(readOnly = true)
    public List<TemplateResumoDTO> listar(Long unidadeId, CategoriaTemplate categoria, boolean arquivados) {
        return listar(unidadeId, categoria, arquivados, null, null);
    }

    /**
     * Galeria de um escopo (sem escopo: os do mailing e os de divulgacao). Os personalizados de um evento nao
     * entram: ficam na aba do evento.
     */
    @Transactional(readOnly = true)
    public List<TemplateResumoDTO> listar(Long unidadeId, CategoriaTemplate categoria, boolean arquivados,
            EscopoTemplate escopo, FinalidadeEmailEvento finalidade) {
        acesso.exigir(unidadeId);
        List<EscopoTemplate> escopos = escopo == null ? List.of(EscopoTemplate.MAILING, EscopoTemplate.EVENTO_DIVULGACAO)
                : List.of(escopo);
        return repository.visiveis(unidadeId, !arquivados, escopos).stream()
                .filter(t -> categoria == null || t.getCategoria() == categoria)
                .filter(t -> finalidade == null || t.getFinalidade() == finalidade).map(this::resumo).toList();
    }

    @Transactional(readOnly = true)
    public TemplateDTO buscar(Long id) {
        return toDTO(visivel(id));
    }

    @Transactional
    public TemplateDTO criar(TemplateRequestDTO dto) {
        exigirEscrita(dto.unidadeId());
        TemplateMailing t = new TemplateMailing();
        t.setEmpresaId(acesso.empresaId());
        t.setUnidadeId(dto.unidadeId());
        t.setCriadoPor(acesso.usuarioId());
        preencher(t, dto);
        repository.saveAndFlush(t);
        TemplateDTO r = toDTO(t);
        auditoria.registrar(ENTIDADE, t.getId(), AcaoAuditoria.CRIACAO, null, auditavel(t));
        return r;
    }

    @Transactional
    public TemplateDTO atualizar(Long id, TemplateRequestDTO dto) {
        TemplateMailing t = editavel(id);
        if (!Objects.equals(t.getUnidadeId(), dto.unidadeId())) {
            throw new NegocioException("UNIDADE_IMUTAVEL", "O template não pode mudar de unidade.");
        }
        Map<String, Object> antes = auditavel(t);
        JsonNode jsonAntes = ler(t.getConteudoJson());
        String mjmlAntes = t.getMjml();
        String htmlAntes = t.getHtmlCompilado();
        TemplateMailingVersao anterior = versaoAtual(t);
        preencher(t, dto);
        // o jsonb volta formatado de outro jeito: compara o conteudo, nao o texto
        if (!Objects.equals(jsonAntes, ler(t.getConteudoJson())) || !Objects.equals(mjmlAntes, t.getMjml())
                || !Objects.equals(htmlAntes, t.getHtmlCompilado())) {
            novaVersao(t, anterior);
        }
        repository.saveAndFlush(t);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, auditavel(t));
        return toDTO(t);
    }

    @Transactional
    public TemplateDTO duplicar(Long id, DuplicarTemplateDTO dto) {
        TemplateMailing origem = visivel(id);
        exigirEscrita(dto.unidadeId());
        TemplateMailing t = new TemplateMailing();
        t.setEmpresaId(acesso.empresaId());
        t.setUnidadeId(dto.unidadeId());
        t.setNome(dto.nome() == null || dto.nome().isBlank() ? copia(origem.getNome()) : dto.nome().trim());
        t.setDescricao(origem.getDescricao());
        t.setCategoria(origem.getCategoria());
        t.setAssunto(origem.getAssunto());
        t.setPreHeader(origem.getPreHeader());
        t.setConteudoJson(origem.getConteudoJson());
        t.setMjml(origem.getMjml());
        t.setHtmlCompilado(origem.getHtmlCompilado());
        t.setThumbnailUrl(origem.getThumbnailUrl());
        t.setModoEdicao(origem.getModoEdicao());
        t.setEscopo(origem.getEscopo());
        t.setFinalidade(origem.getFinalidade());
        t.setCriadoPor(acesso.usuarioId());
        t.setAtualizadoPor(acesso.usuarioId());
        repository.saveAndFlush(t);
        auditoria.registrar(ENTIDADE, t.getId(), AcaoAuditoria.CRIACAO, null,
                Map.of("duplicadoDe", id, "nome", t.getNome()));
        return toDTO(t);
    }

    /** Arquiva (some da galeria) ou devolve a galeria. */
    @Transactional
    public TemplateResumoDTO arquivar(Long id, boolean arquivar) {
        TemplateMailing t = editavel(id);
        t.setAtivo(!arquivar);
        if (arquivar) {
            t.setPadrao(false);
        }
        repository.saveAndFlush(t);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, null, Map.of("ativo", t.isAtivo()));
        return resumo(t);
    }

    /**
     * Marca (ou desmarca) o template de evento como o padrao da finalidade no nivel dele. Vale tambem para os de
     * fabrica (do sistema), que nao podem ser editados mas podem ser escolhidos pelo SUPER_ADMIN.
     */
    @Transactional
    public TemplateResumoDTO padrao(Long id, boolean padrao) {
        TemplateMailing t = visivel(id);
        exigirEscrita(t.getUnidadeId());
        if (t.getEventoId() != null || t.getEscopo() != EscopoTemplate.EVENTO_TRANSACIONAL) {
            throw new NegocioException("TEMPLATE_SEM_PADRAO",
                    "Só os templates dos e-mails automáticos dos eventos podem ser o padrão.");
        }
        if (t.getEmpresaId() == null) {
            // o de fabrica e compartilhado por todas as empresas: a escolha vira uma copia geral da empresa
            if (!padrao) {
                throw new NegocioException("TEMPLATE_SISTEMA",
                        "O padrão de fábrica vale para todas as empresas. Para trocá-lo, marque outro template como padrão.");
            }
            t = copiaGeralDaEmpresa(t);
            id = t.getId();
        }
        definirPadrao(t, padrao);
        t.setAtualizadoPor(acesso.usuarioId());
        repository.saveAndFlush(t);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, null, Map.of("padrao", t.isPadrao()));
        return resumo(t);
    }

    @Transactional
    public void excluir(Long id) {
        TemplateMailing t = editavel(id);
        Map<String, Object> antes = auditavel(t);
        repository.delete(t);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    /** Miniatura gerada pelo editor ao salvar (PNG ou JPG). */
    @Transactional
    public TemplateResumoDTO miniatura(Long id, MultipartFile arquivo) {
        TemplateMailing t = editavel(id);
        if (arquivo == null || arquivo.isEmpty() || arquivo.getSize() > MINIATURA_MAXIMA) {
            throw new NegocioException("MINIATURA_INVALIDA", "Envie uma imagem de até 2 MB.");
        }
        byte[] bytes;
        try {
            bytes = arquivo.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String tipo = MidiaService.tipo(bytes);
        if (!"image/png".equals(tipo) && !"image/jpeg".equals(tipo)) {
            throw new NegocioException("MINIATURA_INVALIDA", "A miniatura deve ser PNG ou JPG.");
        }
        Arquivo a = arquivos.gravar(bytes, "miniatura-template-" + id + ("image/png".equals(tipo) ? ".png" : ".jpg"),
                TipoUpload.IMAGEM, true);
        t.setThumbnailUrl(ArquivoService.URL_PUBLICA + a.getId());
        repository.saveAndFlush(t);
        return resumo(t);
    }

    @Transactional(readOnly = true)
    public List<TemplateVersaoDTO> versoes(Long id) {
        visivel(id);
        return versoes.findByTemplateIdOrderByVersaoDesc(id).stream()
                .map(v -> new TemplateVersaoDTO(v.getVersao(), v.getCriadoEm(), nomeUsuario(v.getCriadoPor()), null,
                        null, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public TemplateVersaoDTO versao(Long id, int numero) {
        visivel(id);
        TemplateMailingVersao v = versoes.findByTemplateIdAndVersao(id, numero)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Versão do template", numero));
        return new TemplateVersaoDTO(v.getVersao(), v.getCriadoEm(), nomeUsuario(v.getCriadoPor()),
                ler(v.getConteudoJson()), v.getMjml(), v.getHtmlCompilado());
    }

    /** Volta o conteudo de uma versao anterior (o atual vira mais uma versao). */
    @Transactional
    public TemplateDTO restaurar(Long id, int numero) {
        TemplateMailing t = editavel(id);
        TemplateMailingVersao v = versoes.findByTemplateIdAndVersao(id, numero)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Versão do template", numero));
        TemplateMailingVersao anterior = versaoAtual(t);
        t.setConteudoJson(v.getConteudoJson());
        t.setMjml(v.getMjml());
        t.setHtmlCompilado(v.getHtmlCompilado());
        t.setAtualizadoPor(acesso.usuarioId());
        novaVersao(t, anterior);
        repository.saveAndFlush(t);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, null, Map.of("restauradaVersao", numero));
        return toDTO(t);
    }

    // ------------------------------ apoio ------------------------------

    private void preencher(TemplateMailing t, TemplateRequestDTO dto) {
        if ((dto.conteudoJson() == null || dto.conteudoJson().isNull()) && (dto.mjml() == null || dto.mjml().isBlank())) {
            throw new NegocioException("CONTEUDO_OBRIGATORIO", "O template precisa do conteúdo do editor.");
        }
        // o personalizado de um evento nao muda de escopo nem de finalidade
        if (t.getEventoId() == null) {
            EscopoTemplate escopo = dto.escopo() == null ? EscopoTemplate.MAILING : dto.escopo();
            if (escopo == EscopoTemplate.EVENTO_TRANSACIONAL && dto.finalidade() == null) {
                throw new NegocioException("FINALIDADE_OBRIGATORIA",
                        "Informe para qual e-mail do evento é este template.");
            }
            t.setEscopo(escopo);
            t.setFinalidade(escopo == EscopoTemplate.MAILING ? null : dto.finalidade());
        }
        // global (sem unidade): os campos extras variam por unidade, entao qualquer contato.<chave> e aceito
        variaveis.validar(contexto(t.getEscopo()), t.getUnidadeId(), dto.assunto(), dto.preHeader(), dto.html());
        definirPadrao(t, Boolean.TRUE.equals(dto.padrao()));
        t.setNome(dto.nome().trim());
        t.setDescricao(vazio(dto.descricao()));
        t.setCategoria(dto.categoria());
        t.setAssunto(vazio(dto.assunto()));
        t.setPreHeader(vazio(dto.preHeader()));
        t.setModoEdicao(dto.modoEdicao());
        t.setConteudoJson(dto.conteudoJson() == null || dto.conteudoJson().isNull() ? null
                : json.writeValueAsString(dto.conteudoJson()));
        t.setMjml(t.getConteudoJson() == null ? dto.mjml() : null);
        t.setHtmlCompilado(SanitizadorHtmlEmail.limpar(dto.html()));
        t.setAtualizadoPor(acesso.usuarioId());
    }

    /** Variaveis aceitas pelo escopo: os de evento usam as da inscricao. */
    static ContextoVariaveis contexto(EscopoTemplate escopo) {
        return escopo == null || escopo == EscopoTemplate.MAILING ? ContextoVariaveis.MAILING_CONTATO
                : ContextoVariaveis.EVENTO_INSCRICAO;
    }

    /** Padrao da finalidade no nivel (unidade ou sistema): marca este e desmarca o anterior. */
    private void definirPadrao(TemplateMailing t, boolean padrao) {
        if (!padrao || t.getEventoId() != null || t.getEscopo() != EscopoTemplate.EVENTO_TRANSACIONAL) {
            t.setPadrao(false);
            return;
        }
        if (!t.isAtivo()) {
            throw new NegocioException("TEMPLATE_ARQUIVADO", "Um template arquivado não pode ser o padrão.");
        }
        for (TemplateMailing outro : repository.padroesNoNivel(t.getEmpresaId(), t.getUnidadeId(), t.getFinalidade())) {
            if (!Objects.equals(outro.getId(), t.getId())) {
                outro.setPadrao(false);
                repository.saveAndFlush(outro);
            }
        }
        t.setPadrao(true);
    }

    private TemplateMailingVersao versaoAtual(TemplateMailing t) {
        TemplateMailingVersao v = new TemplateMailingVersao();
        v.setTemplateId(t.getId());
        v.setVersao(t.getVersao());
        v.setConteudoJson(t.getConteudoJson());
        v.setMjml(t.getMjml());
        v.setHtmlCompilado(t.getHtmlCompilado());
        v.setCriadoPor(t.getAtualizadoPor() == null ? t.getCriadoPor() : t.getAtualizadoPor());
        return v;
    }

    /** Guarda o conteudo atual como versao antes de troca-lo (usado tambem pelos templates de evento). */
    public void guardarVersao(TemplateMailing t) {
        novaVersao(t, versaoAtual(t));
    }

    /** Guarda o conteudo anterior e sobe a versao. */
    void novaVersao(TemplateMailing t, TemplateMailingVersao anterior) {
        versoes.save(anterior);
        t.setVersao(t.getVersao() + 1);
        versoes.apagarAntigas(t.getId(), t.getVersao() - VERSOES_GUARDADAS);
    }

    /** Copia geral (sem unidade) de um template de fabrica para a empresa do usuario logado. */
    private TemplateMailing copiaGeralDaEmpresa(TemplateMailing origem) {
        TemplateMailing t = new TemplateMailing();
        t.setEmpresaId(acesso.empresaId());
        t.setNome(origem.getNome());
        t.setDescricao(origem.getDescricao());
        t.setCategoria(origem.getCategoria());
        t.setAssunto(origem.getAssunto());
        t.setPreHeader(origem.getPreHeader());
        t.setConteudoJson(origem.getConteudoJson());
        t.setMjml(origem.getMjml());
        t.setHtmlCompilado(origem.getHtmlCompilado());
        t.setThumbnailUrl(origem.getThumbnailUrl());
        t.setModoEdicao(origem.getModoEdicao());
        t.setEscopo(origem.getEscopo());
        t.setFinalidade(origem.getFinalidade());
        t.setCriadoPor(acesso.usuarioId());
        t.setAtualizadoPor(acesso.usuarioId());
        repository.saveAndFlush(t);
        auditoria.registrar(ENTIDADE, t.getId(), AcaoAuditoria.CRIACAO, null,
                Map.of("duplicadoDe", origem.getId(), "nome", t.getNome()));
        return t;
    }

    private TemplateMailing visivel(Long id) {
        TemplateMailing t = repository.findById(id)
                .filter(x -> x.getEmpresaId() == null || x.getEmpresaId().equals(acesso.empresaId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Template", id));
        if (t.isGlobal()) {
            acesso.exigirPerfil();
        } else {
            acesso.exigir(t.getUnidadeId());
        }
        return t;
    }

    private TemplateMailing editavel(Long id) {
        TemplateMailing t = visivel(id);
        if (t.isSistema()) {
            throw new NegocioException("TEMPLATE_SISTEMA",
                    "Templates de fábrica não podem ser alterados nem apagados. Duplique para personalizar.");
        }
        exigirEscrita(t.getUnidadeId());
        return t;
    }

    /** Da unidade: gestores; global: SUPER_ADMIN. */
    private void exigirEscrita(Long unidadeId) {
        if (unidadeId == null) {
            acesso.exigirPerfil();
            if (!acesso.isSuperAdmin()) {
                throw new AcessoNegadoException("Somente o SUPER_ADMIN gerencia templates globais.");
            }
        } else {
            acesso.exigirGestao(unidadeId);
        }
    }

    private boolean podeEditar(TemplateMailing t) {
        return !t.isSistema() && (t.isGlobal() ? acesso.isSuperAdmin() : acesso.isGestao());
    }

    private String nomeUsuario(Long id) {
        return id == null ? null : usuarios.findById(id).map(Usuario::getNome).orElse(null);
    }

    private String absoluta(String url) {
        if (url == null || !url.startsWith("/")) {
            return url;
        }
        return (apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl) + url;
    }

    private JsonNode ler(String s) {
        return s == null ? null : json.readTree(s);
    }

    private static String copia(String nome) {
        String n = nome + " (cópia)";
        return n.length() > 120 ? n.substring(0, 120) : n;
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private Map<String, Object> auditavel(TemplateMailing t) {
        return Map.of("nome", t.getNome(), "categoria", t.getCategoria(), "modoEdicao", t.getModoEdicao(), "versao",
                t.getVersao(), "ativo", t.isAtivo());
    }

    TemplateResumoDTO resumo(TemplateMailing t) {
        return new TemplateResumoDTO(t.getId(), t.getUnidadeId(), t.getNome(), t.getDescricao(), t.getCategoria(),
                t.getModoEdicao(), t.isSistema(), t.isAtivo(), t.getVersao(), absoluta(t.getThumbnailUrl()),
                podeEditar(t), t.getAtualizadoEm(), t.getEscopo(), t.getFinalidade(), t.getEventoId(), t.isPadrao());
    }

    TemplateDTO toDTO(TemplateMailing t) {
        return new TemplateDTO(t.getId(), t.getUnidadeId(), t.getNome(), t.getDescricao(), t.getCategoria(),
                t.getAssunto(), t.getPreHeader(), t.getModoEdicao(), t.isSistema(), t.isAtivo(), t.getVersao(),
                absoluta(t.getThumbnailUrl()), podeEditar(t), ler(t.getConteudoJson()), t.getMjml(),
                t.getHtmlCompilado(), t.getCriadoEm(), t.getAtualizadoEm(), t.getEscopo(), t.getFinalidade(),
                t.getEventoId(), t.isPadrao());
    }
}
