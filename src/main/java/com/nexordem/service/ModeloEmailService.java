package com.nexordem.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.ModeloEmailDTO;
import com.nexordem.dto.ModeloEmailRequestDTO;
import com.nexordem.dto.PreviaEmailDTO;
import com.nexordem.dto.PreviaEmailRequestDTO;
import com.nexordem.dto.VariavelEmailDTO;
import com.nexordem.email.ContextoEmail;
import com.nexordem.email.TemplateEmail;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.ModeloEmail;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.Perfil;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.ModeloEmailRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.security.EventoAcessoService;

import lombok.RequiredArgsConstructor;

/**
 * Modelos de e-mail. Os do sistema todo (sem unidade) sao do SUPER_ADMIN; os de uma unidade, dos gestores dela.
 * Nos e-mails automaticos, um modelo ativo da unidade do evento vale mais que o do sistema.
 */
@Service
@RequiredArgsConstructor
public class ModeloEmailService {

    private static final String ENTIDADE = "ModeloEmail";

    private final ModeloEmailRepository repository;
    private final UnidadeRepository unidadeRepository;
    private final InscricaoEventoRepository inscricoes;
    private final EscopoUnidadeService escopo;
    private final EventoAcessoService acesso;
    private final AuditoriaService auditoria;
    private final TemplateEmail template;
    private final ContextoEmail contexto;

    @Transactional(readOnly = true)
    public List<ModeloEmailDTO> listar() {
        exigirGestorOuAdmin();
        return escopo.unidadesPermitidas().map(repository::listarVisiveis).orElseGet(repository::listarTodos)
                .stream().map(ModeloEmailService::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public ModeloEmailDTO buscar(Long id) {
        return toDTO(carregar(id));
    }

    public List<VariavelEmailDTO> variaveis() {
        return TemplateEmail.VARIAVEIS.stream().map(v -> new VariavelEmailDTO(v.nome(), v.descricao(), v.exemplo()))
                .toList();
    }

    @Transactional
    public ModeloEmailDTO criar(ModeloEmailRequestDTO dto) {
        ModeloEmail m = new ModeloEmail();
        m.setUnidade(unidadeDoModelo(dto.unidadeId()));
        preencher(m, dto);
        repository.saveAndFlush(m);
        ModeloEmailDTO r = toDTO(m);
        auditoria.registrar(ENTIDADE, m.getId(), AcaoAuditoria.CRIACAO, null, r);
        return r;
    }

    @Transactional
    public ModeloEmailDTO atualizar(Long id, ModeloEmailRequestDTO dto) {
        ModeloEmail m = carregar(id);
        exigirEdicao(m.getUnidade());
        ModeloEmailDTO antes = toDTO(m);
        if (!m.isPadrao()) {
            m.setUnidade(unidadeDoModelo(dto.unidadeId()));
        }
        preencher(m, dto);
        repository.saveAndFlush(m);
        ModeloEmailDTO depois = toDTO(m);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public void excluir(Long id) {
        ModeloEmail m = carregar(id);
        exigirEdicao(m.getUnidade());
        if (m.isPadrao()) {
            throw new NegocioException("MODELO_PADRAO", "Modelos que vêm com o sistema não podem ser excluídos;"
                    + " edite o texto ou desative.");
        }
        ModeloEmailDTO antes = toDTO(m);
        repository.delete(m);
        repository.flush();
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    /** Mostra o e-mail como vai chegar, com os dados de uma inscricao real ou de exemplo. */
    @Transactional(readOnly = true)
    public PreviaEmailDTO previsualizar(PreviaEmailRequestDTO dto) {
        exigirGestorOuAdmin();
        ContextoEmail.Contexto ctx;
        String dadosDe;
        String codigo = dto.codigoInscricao() == null ? "" : dto.codigoInscricao().trim().toUpperCase();
        if (codigo.isEmpty()) {
            String nome = null;
            if (dto.unidadeId() != null) {
                escopo.verificarAcesso(dto.unidadeId());
                nome = unidadeRepository.findById(dto.unidadeId())
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", dto.unidadeId())).getNome();
            }
            ctx = contexto.ficticio(dto.unidadeId(), nome);
            dadosDe = "Dados de exemplo";
        } else {
            InscricaoEvento i = inscricoes.findByCodigo(codigo)
                    .orElseThrow(() -> new NegocioException("INSCRICAO_NAO_ENCONTRADA",
                            "Nenhuma inscrição com o código " + codigo + "."));
            acesso.exigirOrganizacao(i.getEvento());
            ctx = contexto.daInscricao(i, false);
            dadosDe = i.getPessoa().getNomeCompleto() + " · " + i.getEvento().getTitulo();
        }
        return new PreviaEmailDTO(template.assunto(dto.assunto(), ctx.valores()),
                template.corpo(dto.corpoHtml(), ctx.valores(), ctx.brutos(), ctx.marca()), dadosDe);
    }

    private void preencher(ModeloEmail m, ModeloEmailRequestDTO dto) {
        template.validar(dto.assunto());
        template.validar(dto.corpoHtml());
        if (m.isPadrao() && m.getFinalidade() != dto.finalidade()) {
            throw new NegocioException("MODELO_PADRAO", "A finalidade de um modelo do sistema não muda.");
        }
        m.setNome(dto.nome().trim());
        m.setFinalidade(dto.finalidade());
        m.setAssunto(dto.assunto().trim());
        m.setCorpoHtml(dto.corpoHtml());
        m.setAtivo(dto.ativo() == null || dto.ativo());
    }

    private ModeloEmail carregar(Long id) {
        exigirGestorOuAdmin();
        ModeloEmail m = repository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Modelo de e-mail", id));
        if (m.getUnidade() != null && !escopo.podeAcessar(m.getUnidade().getId())) {
            throw new RecursoNaoEncontradoException("Modelo de e-mail", id);
        }
        return m;
    }

    private void exigirGestorOuAdmin() {
        Perfil p = escopo.usuarioLogado().getPerfil();
        if (p != Perfil.SUPER_ADMIN && p != Perfil.GESTOR) {
            throw new AcessoNegadoException("Apenas administradores e gestores mantêm modelos de e-mail.");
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

    static ModeloEmailDTO toDTO(ModeloEmail m) {
        return new ModeloEmailDTO(m.getId(), m.getUnidade() == null ? null : m.getUnidade().getId(),
                m.getUnidade() == null ? null : m.getUnidade().getNome(), m.getNome(), m.getFinalidade(),
                m.getAssunto(), m.getCorpoHtml(), m.isAtivo(), m.isPadrao(), m.getAtualizadoEm());
    }
}
