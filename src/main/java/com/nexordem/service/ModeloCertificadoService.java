package com.nexordem.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.certificado.CampoPosicionado;
import com.nexordem.certificado.ContextoCertificado;
import com.nexordem.certificado.GeradorCertificado;
import com.nexordem.dto.FundoCertificadoDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.repository.ArquivoRepository;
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
import com.nexordem.logotipo.LogotiposImpressao;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.ModeloCertificadoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.variaveis.ContextoVariaveis;
import com.nexordem.variaveis.VariavelRegistry;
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
    private final GeradorCertificado gerador;
    private final ArquivoService arquivos;
    private final ArquivoRepository arquivoRepository;
    private final VariavelRegistry variaveis;
    private final com.nexordem.mailing.repository.MidiaRepository midias;

    /** Nome com que o fundo e guardado: marca de que o arquivo foi enviado como fundo de certificado. */
    private static final String NOME_FUNDO = "fundo-certificado";

    @Transactional(readOnly = true)
    public List<ModeloCertificadoDTO> listar() {
        exigirGestorOuAdmin();
        return repository.listarVisiveis(escopo.exigirEmpresaId(), escopo.idsPermitidos())
                .stream().map(this::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public ModeloCertificadoDTO buscar(Long id) {
        return toDTO(carregar(id));
    }

    public List<VariavelEmailDTO> variaveis() {
        return variaveis.legado(ContextoVariaveis.CERTIFICADO, null);
    }

    @Transactional
    public ModeloCertificadoDTO criar(ModeloCertificadoRequestDTO dto) {
        ModeloCertificado m = new ModeloCertificado();
        m.setEmpresaId(escopo.exigirEmpresaId());
        m.setTipo(dto.tipo() == null ? TipoModeloCertificado.HTML : dto.tipo());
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
    @Transactional(readOnly = true)
    public byte[] previsualizar(PreviaCertificadoRequestDTO dto) {
        exigirGestorOuAdmin();
        TipoModeloCertificado tipo = dto.tipo() == null ? TipoModeloCertificado.HTML : dto.tipo();
        validarConteudo(tipo, dto.htmlConteudo(), dto.versoHtml(), dto.imagemFundoId(), dto.campos());
        if (tipo == TipoModeloCertificado.IMAGEM_FUNDO) {
            fundoAcessivel(dto.imagemFundoId());
        }
        if (dto.unidadeId() != null) {
            escopo.verificarAcesso(dto.unidadeId());
        }
        var ctx = contexto.ficticio(template, null, dto.unidadeId());
        var modelo = new GeradorCertificado.Modelo(tipo,
                dto.orientacao() == null ? OrientacaoCertificado.PAISAGEM : dto.orientacao(), dto.htmlConteudo(),
                dto.cssConteudo(), dto.versoHtml(), dto.imagemFundoId(),
                dto.campos() == null ? List.of() : dto.campos());
        return gerador.gerar(modelo, ctx, Boolean.TRUE.equals(dto.verso()));
    }

    /** Recebe o fundo (PNG, JPG ou PDF; do PDF so a primeira pagina e usada). */
    @Transactional
    public FundoCertificadoDTO receberFundo(MultipartFile arquivo) {
        exigirGestorOuAdmin();
        byte[] conteudo;
        try {
            conteudo = arquivo == null ? new byte[0] : arquivo.getBytes();
        } catch (IOException e) {
            throw new NegocioException("ARQUIVO_VAZIO", "Envie um arquivo.");
        }
        if (conteudo.length == 0) {
            throw new NegocioException("ARQUIVO_VAZIO", "Envie um arquivo.");
        }
        Arquivo a = arquivos.gravar(conteudo, NOME_FUNDO, TipoUpload.IMAGEM_OU_PDF, false);
        if ("image/webp".equals(a.getContentType())) {
            throw new NegocioException("TIPO_ARQUIVO_INVALIDO", "Para o fundo, envie PNG, JPG ou PDF.");
        }
        if ("application/pdf".equals(a.getContentType())) {
            try (PDDocument d = Loader.loadPDF(conteudo)) {
                if (d.getNumberOfPages() == 0) {
                    throw new NegocioException("FUNDO_INVALIDO", "O PDF não tem páginas.");
                }
            } catch (IOException e) {
                throw new NegocioException("FUNDO_INVALIDO", "Não foi possível ler este PDF.");
            }
        }
        return new FundoCertificadoDTO(a.getId(), a.getContentType());
    }

    /** Imagem do fundo para o editor (PDF vira PNG da primeira pagina). */
    @Transactional(readOnly = true)
    public ImagemFundo imagemFundo(UUID id) {
        exigirGestorOuAdmin();
        Arquivo a = fundoAcessivel(id);
        byte[] conteudo = arquivos.conteudo(a);
        if (!"application/pdf".equals(a.getContentType())) {
            return new ImagemFundo(a.getContentType(), conteudo);
        }
        try (PDDocument d = Loader.loadPDF(conteudo); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 110);
            ImageIO.write(img, "png", out);
            return new ImagemFundo("image/png", out.toByteArray());
        } catch (IOException e) {
            throw new NegocioException("FUNDO_INVALIDO", "Não foi possível ler este PDF.");
        }
    }

    /** Unidade de um template (nula = do sistema, so o SUPER_ADMIN); confere a permissao de edicao. */
    public Unidade unidadeEditavel(Long unidadeId) {
        return unidadeDoModelo(unidadeId);
    }

    /** Confere se o usuario pode alterar algo desta unidade (nula = do sistema). */
    public void exigirEdicaoDe(Unidade unidade) {
        exigirEdicao(unidade);
    }

    /** So administradores e gestores usam o editor de certificados. */
    public void exigirEditorCertificados() {
        exigirGestorOuAdmin();
    }

    /**
     * Arquivo que o usuario pode usar no design do certificado (senao, 404): enviado por ele como fundo/imagem,
     * fundo de um modelo que ele ve, imagem da biblioteca de midias de uma unidade dele ou arquivo publico.
     */
    @Transactional(readOnly = true)
    public Arquivo arquivoParaDesign(UUID id) {
        exigirGestorOuAdmin();
        Arquivo a = arquivoRepository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Arquivo", id));
        if (a.isPublico() && (a.getContentType().startsWith("image/") && !a.getContentType().contains("svg"))) {
            return a;
        }
        boolean daBiblioteca = midias.findByArquivoId(id).stream().anyMatch(m -> escopo.podeAcessar(m.getUnidadeId()));
        return daBiblioteca ? a : fundoAcessivel(id);
    }

    /** O fundo enviado pelo proprio usuario ou usado por um modelo que ele ve; senao, 404. */
    private Arquivo fundoAcessivel(UUID id) {
        Arquivo a = arquivoRepository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Fundo", id));
        boolean enviadoPorMim = a.getNomeOriginal().startsWith(NOME_FUNDO)
                && escopo.usuarioLogado().getId().equals(a.getCriadoPor());
        boolean deModeloVisivel = repository.findByImagemFundoId(id).stream()
                .anyMatch(m -> m.getUnidade() == null ? m.getEmpresaId().equals(escopo.empresaId())
                        : escopo.podeAcessar(m.getUnidade().getId()));
        if (!enviadoPorMim && !deModeloVisivel) {
            throw new RecursoNaoEncontradoException("Fundo", id);
        }
        return a;
    }

    public record ImagemFundo(String contentType, byte[] conteudo) {
    }

    private void validarConteudo(TipoModeloCertificado tipo, String html, String verso, UUID fundoId,
            List<CampoPosicionado> campos) {
        template.validar(verso);
        if (tipo == TipoModeloCertificado.HTML) {
            if (html == null || html.isBlank()) {
                throw new NegocioException("HTML_OBRIGATORIO", "Informe o HTML da frente.");
            }
            template.validar(html);
            return;
        }
        if (fundoId == null) {
            throw new NegocioException("FUNDO_OBRIGATORIO", "Envie a imagem de fundo do certificado.");
        }
        if (campos == null) {
            return;
        }
        if (campos.size() > 40) {
            throw new NegocioException("CAMPOS_DEMAIS", "Use no máximo 40 campos.");
        }
        for (CampoPosicionado c : campos) {
            if (c.tipo() == null || !dentro(c.x(), 0, 100) || !dentro(c.y(), 0, 100) || !dentro(c.largura(), 0.5, 100)
                    || !dentro(c.altura(), 0, 100) || (c.tipo() == CampoPosicionado.Tipo.TEXTO
                            && (!dentro(c.tamanho(), 4, 200) || c.conteudo() == null || c.conteudo().length() > 2000))
                    || (c.cor() != null && !c.cor().matches("#[0-9a-fA-F]{6}"))) {
                throw new NegocioException("CAMPO_INVALIDO", "Há um campo com posição, tamanho ou cor inválidos.");
            }
            if (c.tipo() == CampoPosicionado.Tipo.TEXTO) {
                template.validar(c.conteudo());
            }
            if (c.tipo() == CampoPosicionado.Tipo.LOGOTIPO
                    && (!LogotiposImpressao.chaveValida(c.conteudo()) || !dentro(c.altura(), 0.5, 100))) {
                throw new NegocioException("CAMPO_INVALIDO", "Há um logotipo sem a escolha de qual logo usar.");
            }
        }
    }

    private static String nulo(String s) {
        return s == null ? "" : s;
    }

    private static boolean dentro(double v, double min, double max) {
        return !Double.isNaN(v) && v >= min && v <= max;
    }

    private void preencher(ModeloCertificado m, ModeloCertificadoRequestDTO dto) {
        validarConteudo(m.getTipo(), dto.htmlConteudo(), dto.versoHtml(), dto.imagemFundoId(), dto.campos());
        List<String> textos = new java.util.ArrayList<>(List.of(nulo(dto.htmlConteudo()), nulo(dto.versoHtml())));
        if (dto.campos() != null) {
            dto.campos().stream().filter(c -> c.tipo() == CampoPosicionado.Tipo.TEXTO)
                    .forEach(c -> textos.add(nulo(c.conteudo())));
        }
        variaveis.validar(ContextoVariaveis.CERTIFICADO, null, textos.toArray(String[]::new));
        if (m.getTipo() == TipoModeloCertificado.IMAGEM_FUNDO) {
            UUID atual = m.getImagemFundo() == null ? null : m.getImagemFundo().getId();
            if (!dto.imagemFundoId().equals(atual)) {
                Arquivo a = fundoAcessivel(dto.imagemFundoId());
                if (!a.getNomeOriginal().startsWith(NOME_FUNDO)) {
                    throw new NegocioException("FUNDO_OBRIGATORIO", "Imagem de fundo não encontrada.");
                }
                m.setImagemFundo(a);
            }
            m.setCamposPosicionados(gerador.escreverCampos(dto.campos()));
        }
        m.setNome(dto.nome().trim());
        m.setOrientacao(dto.orientacao());
        m.setHtmlConteudo(dto.htmlConteudo() == null || dto.htmlConteudo().isBlank() ? null : dto.htmlConteudo());
        m.setCssConteudo(dto.cssConteudo());
        m.setVersoHtml(dto.versoHtml() == null || dto.versoHtml().isBlank() ? null : dto.versoHtml());
        m.setAtivo(dto.ativo() == null || dto.ativo());
    }

    ModeloCertificado carregar(Long id) {
        exigirGestorOuAdmin();
        ModeloCertificado m = repository.findById(id).filter(x -> x.getEmpresaId().equals(escopo.exigirEmpresaId()))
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
        m.put("tipo", d.tipo());
        m.put("tamanhoHtml", d.htmlConteudo() == null ? 0 : d.htmlConteudo().length());
        m.put("fundo", d.imagemFundoId());
        m.put("campos", d.campos() == null ? 0 : d.campos().size());
        m.put("tamanhoCss", d.cssConteudo() == null ? 0 : d.cssConteudo().length());
        m.put("temVerso", d.versoHtml() != null);
        return m;
    }

    ModeloCertificadoDTO toDTO(ModeloCertificado m) {
        return new ModeloCertificadoDTO(m.getId(), m.getUnidade() == null ? null : m.getUnidade().getId(),
                m.getUnidade() == null ? null : m.getUnidade().getNome(), m.getNome(), m.getTipo(), m.getOrientacao(),
                m.getHtmlConteudo(), m.getCssConteudo(), m.getVersoHtml(),
                m.getImagemFundo() == null ? null : m.getImagemFundo().getId(),
                m.getImagemFundo() == null ? null : m.getImagemFundo().getContentType(),
                gerador.lerCampos(m.getCamposPosicionados()), m.isAtivo(), m.isPadrao(), m.getAtualizadoEm());
    }
}
