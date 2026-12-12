package com.nexordem.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.certificado.design.ValidadorDesign;
import com.nexordem.dto.CertificadoTemplateDTO;
import com.nexordem.dto.CertificadoTemplateRequestDTO;
import com.nexordem.dto.CertificadoTemplateVersaoDTO;
import com.nexordem.entidade.CertificadoTemplate;
import com.nexordem.entidade.CertificadoTemplateVersao;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.CategoriaCertificado;
import com.nexordem.enumerator.OrientacaoCertificado;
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
 * Templates de certificado do editor visual: criar, abrir e salvar (cada salvamento e uma versao imutavel).
 * Galeria, duplicar, restaurar versao e templates de fabrica chegam na fase 7.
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
    private final ObjectMapper json;

    @Transactional(readOnly = true)
    public List<CertificadoTemplateDTO> listar() {
        modelos.exigirEditorCertificados();
        List<CertificadoTemplate> lista = escopo.unidadesPermitidas().map(repository::visiveis)
                .orElseGet(repository::todosSemEvento);
        return lista.stream().map(t -> toDTO(t, false)).toList();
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
        modelos.exigirEdicaoDe(t.getUnidade());
        Map<String, Object> antes = resumo(t);
        String design = validar(dto.design(), t.getUnidade());
        preencher(t, dto, design);
        t.setVersaoAtual(t.getVersaoAtual() + 1);
        t.setAtualizadoPor(usuarioId());
        repository.saveAndFlush(t);
        novaVersao(t, design);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, resumo(t));
        return toDTO(t, true);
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
        t.setOrientacao("RETRATO".equals(dto.design().path("pagina").path("orientacao").asString())
                ? OrientacaoCertificado.RETRATO
                : OrientacaoCertificado.PAISAGEM);
        t.setDesignJson(design);
    }

    /** Valida (fontes do catalogo e as enviadas pela unidade) e guarda sem o que o backend preenche ao desenhar. */
    private String validar(JsonNode design, Unidade u) {
        Set<String> extras = u == null ? Set.of()
                : fontes.findByUnidadeIdAndAtivoTrueOrderByFamiliaAscPesoAscEstiloAsc(u.getId()).stream()
                        .map(f -> f.getFamilia()).collect(Collectors.toSet());
        ValidadorDesign.validar(design, extras);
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
        CertificadoTemplate t = repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Template de certificado", id));
        if (t.getUnidade() != null && !escopo.podeAcessar(t.getUnidade().getId())) {
            throw new RecursoNaoEncontradoException("Template de certificado", id);
        }
        return t;
    }

    private boolean podeEditar(CertificadoTemplate t) {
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
                t.getAtualizadoEm(), podeEditar(t), comDesign ? json.readTree(t.getDesignJson()) : null);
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
