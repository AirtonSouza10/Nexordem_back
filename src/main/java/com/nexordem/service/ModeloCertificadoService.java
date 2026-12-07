package com.nexordem.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.certificado.ContextoCertificado;
import com.nexordem.certificado.TemplateCertificado;
import com.nexordem.dto.ModeloCertificadoDTO;
import com.nexordem.dto.ModeloCertificadoRequestDTO;
import com.nexordem.dto.PreviaCertificadoRequestDTO;
import com.nexordem.dto.VariavelEmailDTO;
import com.nexordem.entidade.ModeloCertificado;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.TipoModeloCertificado;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.ModeloCertificadoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.security.EscopoUnidadeService;

import lombok.RequiredArgsConstructor;

/**
 * Modelos de certificado (mesmo escopo dos modelos de e-mail): o administrador geral mantem os do sistema todo;
 * o gestor mantem os das suas unidades e ve os do sistema.
 */
@Service
@RequiredArgsConstructor
public class ModeloCertificadoService {

    private static final String ENTIDADE = "ModeloCertificado";

    private final ModeloCertificadoRepository repository;
    private final UnidadeRepository unidadeRepository;
    private final EscopoUnidadeService escopo;
    private final AuditoriaService auditoria;
    private final TemplateCertificado template;
    private final ContextoCertificado contexto;

    @Transactional(readOnly = true)
    public List<ModeloCertificadoDTO> listar() {
        exigirGestorOuAdmin();
        return escopo.unidadesPermitidas().map(repository::listarVisiveis).orElseGet(repository::listarTodos)
                .stream().map(ModeloCertificadoService::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public ModeloCertificadoDTO buscar(Long id) {
        return toDTO(carregar(id));
    }

    public List<VariavelEmailDTO> variaveis() {
        return ContextoCertificado.VARIAVEIS.stream()
                .map(v -> new VariavelEmailDTO(v.nome(), v.descricao(), v.exemplo())).toList();
    }

    @Transactional
    public ModeloCertificadoDTO criar(ModeloCertificadoRequestDTO dto) {
        ModeloCertificado m = new ModeloCertificado();
        m.setTipo(TipoModeloCertificado.HTML);
        m.setUnidade(unidadeDoModelo(dto.unidadeId()));
        preencher(m, dto);
        repository.saveAndFlush(m);
        ModeloCertificadoDTO r = toDTO(m);
        auditoria.registrar(ENTIDADE, m.getId(), AcaoAuditoria.CRIACAO, null, resumo(r));
        return r;
    }

    @Transactional
    public ModeloCertificadoDTO atualizar(Long id, ModeloCertificadoRequestDTO dto) {
        ModeloCertificado m = carregar(id);
        exigirEdicao(m.getUnidade());
        ModeloCertificadoDTO antes = toDTO(m);
        if (!m.isPadrao()) {
            m.setUnidade(unidadeDoModelo(dto.unidadeId()));
        }
        preencher(m, dto);
        repository.saveAndFlush(m);
        ModeloCertificadoDTO depois = toDTO(m);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, resumo(antes), resumo(depois));
        return depois;
    }

    @Transactional
    public void excluir(Long id) {
        ModeloCertificado m = carregar(id);
        exigirEdicao(m.getUnidade());
        if (m.isPadrao()) {
            throw new NegocioException("MODELO_PADRAO",
                    "Modelos que vêm com o sistema não podem ser excluídos; edite ou desative.");
        }
        ModeloCertificadoDTO antes = toDTO(m);
        try {
            repository.delete(m);
            repository.flush();
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new NegocioException("MODELO_EM_USO",
                    "Este modelo está escolhido em algum evento. Troque o modelo no evento ou desative este.");
        }
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, resumo(antes), null);
    }

    /** PDF com dados de exemplo, para o editor. */
    public byte[] previsualizar(PreviaCertificadoRequestDTO dto) {
        exigirGestorOuAdmin();
        template.validar(dto.htmlConteudo());
        template.validar(dto.versoHtml());
        var ctx = contexto.ficticio(template, null);
        var layout = new TemplateCertificado.Layout(dto.htmlConteudo(), dto.cssConteudo(), dto.versoHtml(),
                dto.orientacao() == null ? OrientacaoCertificado.PAISAGEM : dto.orientacao());
        return template.pdf(layout, ctx.valores(), ctx.brutos(), dto.verso());
    }

    private void preencher(ModeloCertificado m, ModeloCertificadoRequestDTO dto) {
        template.validar(dto.htmlConteudo());
        template.validar(dto.versoHtml());
        m.setNome(dto.nome().trim());
        m.setOrientacao(dto.orientacao());
        m.setHtmlConteudo(dto.htmlConteudo());
        m.setCssConteudo(dto.cssConteudo());
        m.setVersoHtml(dto.versoHtml() == null || dto.versoHtml().isBlank() ? null : dto.versoHtml());
        m.setAtivo(dto.ativo() == null || dto.ativo());
    }

    ModeloCertificado carregar(Long id) {
        exigirGestorOuAdmin();
        ModeloCertificado m = repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Modelo de certificado", id));
        if (m.getUnidade() != null && !escopo.podeAcessar(m.getUnidade().getId())) {
            throw new RecursoNaoEncontradoException("Modelo de certificado", id);
        }
        return m;
    }

    private void exigirGestorOuAdmin() {
        Perfil p = escopo.usuarioLogado().getPerfil();
        if (p != Perfil.SUPER_ADMIN && p != Perfil.GESTOR) {
            throw new AcessoNegadoException("Apenas administradores e gestores mantêm modelos de certificado.");
        }
    }

    private void exigirEdicao(Unidade unidade) {
        exigirGestorOuAdmin();
        if (unidade == null && !escopo.isSuperAdmin()) {
            throw new AcessoNegadoException("Só o administrador geral altera os modelos do sistema todo.");
        }
        if (unidade != null) {
            escopo.verificarAcesso(unidade.getId());
        }
    }

    private Unidade unidadeDoModelo(Long unidadeId) {
        if (unidadeId == null) {
            exigirEdicao(null);
            return null;
        }
        Unidade u = unidadeRepository.findById(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId));
        exigirEdicao(u);
        return u;
    }

    /** Auditoria sem o HTML inteiro (so o tamanho), para nao inflar o historico. */
    private static java.util.Map<String, Object> resumo(ModeloCertificadoDTO d) {
        var m = new java.util.LinkedHashMap<String, Object>();
        m.put("nome", d.nome());
        m.put("unidade", d.unidadeNome());
        m.put("orientacao", d.orientacao());
        m.put("ativo", d.ativo());
        m.put("tamanhoHtml", d.htmlConteudo() == null ? 0 : d.htmlConteudo().length());
        m.put("tamanhoCss", d.cssConteudo() == null ? 0 : d.cssConteudo().length());
        m.put("temVerso", d.versoHtml() != null);
        return m;
    }

    static ModeloCertificadoDTO toDTO(ModeloCertificado m) {
        return new ModeloCertificadoDTO(m.getId(), m.getUnidade() == null ? null : m.getUnidade().getId(),
                m.getUnidade() == null ? null : m.getUnidade().getNome(), m.getNome(), m.getTipo(), m.getOrientacao(),
                m.getHtmlConteudo(), m.getCssConteudo(), m.getVersoHtml(), m.isAtivo(), m.isPadrao(),
                m.getAtualizadoEm());
    }
}
