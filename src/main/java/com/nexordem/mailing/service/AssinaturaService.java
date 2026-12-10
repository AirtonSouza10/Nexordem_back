package com.nexordem.mailing.service;

import java.util.EnumSet;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.email.MarcaEmail;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.Perfil;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.AssinaturaConteudoDTO;
import com.nexordem.mailing.dto.AssinaturaDTO;
import com.nexordem.mailing.dto.AssinaturaRequestDTO;
import com.nexordem.mailing.dto.HtmlDTO;
import com.nexordem.mailing.dto.MarcaUnidadeDTO;
import com.nexordem.mailing.dto.PreviaAssinaturaRequestDTO;
import com.nexordem.mailing.email.RenderizadorAssinatura;
import com.nexordem.mailing.entidade.AssinaturaEmail;
import com.nexordem.mailing.repository.AssinaturaEmailRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.service.AuditoriaService;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

/**
 * Assinaturas de e-mail: pessoais (cada usuario mantem as suas) e da unidade (gestores mantem). Uma padrao por
 * usuario e uma padrao da unidade; no editor vem selecionada a pessoal padrao, senao a da unidade.
 */
@Service
@RequiredArgsConstructor
public class AssinaturaService {

    static final String ENTIDADE = "MailingAssinatura";

    private final AssinaturaEmailRepository repository;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;
    private final MarcaEmail marcas;
    private final UnidadeRepository unidades;
    private final ObjectMapper json;

    @Transactional(readOnly = true)
    public List<AssinaturaDTO> listar(Long unidadeId) {
        acesso.exigir(unidadeId);
        return repository.visiveis(unidadeId, acesso.usuarioId()).stream().map(this::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public AssinaturaDTO buscar(Long id) {
        return toDTO(visivel(id));
    }

    @Transactional
    public AssinaturaDTO criar(AssinaturaRequestDTO dto) {
        exigirEscrita(dto.unidadeId(), dto.daUnidade());
        AssinaturaEmail a = new AssinaturaEmail();
        a.setUnidadeId(dto.unidadeId());
        a.setUsuarioId(dto.daUnidade() ? null : acesso.usuarioId());
        a.setCriadoPor(acesso.usuarioId());
        ajustarPadrao(a, dto.padrao());
        preencher(a, dto);
        repository.saveAndFlush(a);
        AssinaturaDTO r = toDTO(a);
        auditoria.registrar(ENTIDADE, a.getId(), AcaoAuditoria.CRIACAO, null, r);
        return r;
    }

    @Transactional
    public AssinaturaDTO atualizar(Long id, AssinaturaRequestDTO dto) {
        AssinaturaEmail a = editavel(id);
        if (!a.getUnidadeId().equals(dto.unidadeId())) {
            throw new NegocioException("UNIDADE_IMUTAVEL", "A assinatura não pode mudar de unidade.");
        }
        if (a.isDaUnidade() != dto.daUnidade()) {
            throw new NegocioException("ESCOPO_IMUTAVEL",
                    "Não é possível transformar uma assinatura pessoal em da unidade (ou o contrário). Duplique-a.");
        }
        AssinaturaDTO antes = toDTO(a);
        ajustarPadrao(a, dto.padrao());
        preencher(a, dto);
        repository.saveAndFlush(a);
        AssinaturaDTO depois = toDTO(a);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public void excluir(Long id) {
        AssinaturaEmail a = editavel(id);
        AssinaturaDTO antes = toDTO(a);
        repository.delete(a);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    /** HTML da assinatura sem salvar (pre-visualizacao do mini-editor). */
    @Transactional(readOnly = true)
    public HtmlDTO previa(PreviaAssinaturaRequestDTO dto) {
        acesso.exigir(dto.unidadeId());
        return new HtmlDTO(RenderizadorAssinatura.html(dto.conteudo(), marca(dto.unidadeId(), dto.conteudo())));
    }

    /** Logotipo efetivo da unidade (com o fallback) para o bloco "Logo" do editor. */
    @Transactional(readOnly = true)
    public MarcaUnidadeDTO marca(Long unidadeId) {
        acesso.exigir(unidadeId);
        String nome = nomeUnidade(unidadeId);
        MarcaEmail.Marca m = marcas.daUnidade(unidadeId, nome);
        return new MarcaUnidadeDTO(unidadeId, nome, m.logoUrl(), m.largura(), m.altura(), m.alt());
    }

    private void preencher(AssinaturaEmail a, AssinaturaRequestDTO dto) {
        a.setNome(dto.nome().trim());
        a.setPadrao(dto.padrao());
        a.setConteudoJson(json.writeValueAsString(dto.conteudo()));
        a.setHtml(RenderizadorAssinatura.html(dto.conteudo(), marca(dto.unidadeId(), dto.conteudo())));
    }

    /** Antes de gravar: tira a marca das outras do grupo (o indice unico nao aceita duas padrao). */
    private void ajustarPadrao(AssinaturaEmail a, boolean padrao) {
        if (padrao) {
            repository.limparPadrao(a.getUnidadeId(), a.getUsuarioId(), a.getId() == null ? -1L : a.getId());
        }
    }

    private MarcaEmail.Marca marca(Long unidadeId, AssinaturaConteudoDTO c) {
        return Boolean.TRUE.equals(c.usarLogoUnidade()) ? marcas.daUnidade(unidadeId, nomeUnidade(unidadeId)) : null;
    }

    private String nomeUnidade(Long unidadeId) {
        return unidades.findById(unidadeId).orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId))
                .getNome();
    }

    /** A pessoal de outro usuario nao aparece (404, para nao revelar que existe). */
    private AssinaturaEmail visivel(Long id) {
        AssinaturaEmail a = repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Assinatura", id));
        acesso.exigir(a.getUnidadeId());
        if (!a.isDaUnidade() && !a.getUsuarioId().equals(acesso.usuarioId())) {
            throw new RecursoNaoEncontradoException("Assinatura", id);
        }
        return a;
    }

    private AssinaturaEmail editavel(Long id) {
        AssinaturaEmail a = visivel(id);
        exigirEscrita(a.getUnidadeId(), a.isDaUnidade());
        return a;
    }

    private void exigirEscrita(Long unidadeId, boolean daUnidade) {
        if (daUnidade) {
            acesso.exigirGestao(unidadeId);
        } else {
            acesso.exigir(unidadeId);
        }
    }

    private boolean podeEditar(AssinaturaEmail a) {
        return !a.isDaUnidade() || EnumSet.of(Perfil.SUPER_ADMIN, Perfil.GESTOR).contains(acesso.usuario().getPerfil());
    }

    AssinaturaDTO toDTO(AssinaturaEmail a) {
        return new AssinaturaDTO(a.getId(), a.getUnidadeId(), a.getNome(), a.isDaUnidade(), a.isPadrao(),
                json.readValue(a.getConteudoJson(), AssinaturaConteudoDTO.class), a.getHtml(), podeEditar(a),
                a.getCriadoEm(), a.getAtualizadoEm());
    }
}
