package com.nexordem.service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.apache.fontbox.ttf.OTFParser;
import org.apache.fontbox.ttf.OS2WindowsMetricsTable;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.certificado.design.FontesCertificado;
import com.nexordem.dto.FonteCertificadoDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.FonteEnviada;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.FonteEnviadaRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.security.EscopoUnidadeService;

import lombok.RequiredArgsConstructor;

/**
 * Fontes do editor de certificados: as embutidas do sistema (SIL OFL) e as enviadas pela unidade (TTF, OTF, WOFF,
 * WOFF2), com o aceite de que a unidade tem a licenca. Fonte que proibe embutir (fsType restrito) e recusada.
 */
@Service
@RequiredArgsConstructor
public class FonteCertificadoService {

    private static final String ENTIDADE = "FonteCertificado";
    private static final Pattern FAMILIA = Pattern.compile("[\\p{L}\\p{N} ._-]{2,80}");

    private final FonteEnviadaRepository repository;
    private final ArquivoService arquivos;
    private final UnidadeRepository unidades;
    private final ModeloCertificadoService modelos;
    private final EscopoUnidadeService escopo;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public List<FonteCertificadoDTO> listar(Long unidadeId) {
        modelos.exigirEditorCertificados();
        List<FonteCertificadoDTO> r = new ArrayList<>();
        FontesCertificado.FAMILIAS.stream().sorted()
                .forEach(f -> r.add(new FonteCertificadoDTO(null, f, 400, "normal", true, null)));
        if (unidadeId != null) {
            escopo.verificarAcesso(unidadeId);
            repository.findByUnidadeIdAndAtivoTrueOrderByFamiliaAscPesoAscEstiloAsc(unidadeId).forEach(f -> r.add(
                    new FonteCertificadoDTO(f.getId(), f.getFamilia(), f.getPeso(), f.getEstilo(), false,
                            "fonte:" + f.getId())));
        }
        return r;
    }

    @Transactional
    public FonteCertificadoDTO enviar(Long unidadeId, String familia, int peso, String estilo, boolean aceite,
            MultipartFile arquivo) {
        modelos.exigirEditorCertificados();
        if (unidadeId == null) {
            throw new NegocioException("UNIDADE_OBRIGATORIA", "Escolha a unidade dona da fonte.");
        }
        modelos.exigirEdicaoDe(unidades.findById(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId)));
        if (!aceite) {
            throw new NegocioException("LICENCA_FONTE", "Confirme que a unidade tem a licença para usar esta fonte.");
        }
        String nome = familia == null ? "" : familia.trim().replaceAll("\\s+", " ");
        if (!FAMILIA.matcher(nome).matches()) {
            throw new NegocioException("FONTE_NOME", "Dê um nome à fonte (letras, números e espaços).");
        }
        if (FontesCertificado.FAMILIAS.stream().anyMatch(f -> f.equalsIgnoreCase(nome))) {
            throw new NegocioException("FONTE_NOME", "Já existe uma fonte do sistema com este nome.");
        }
        if (peso < 100 || peso > 900 || peso % 100 != 0) {
            throw new NegocioException("FONTE_PESO", "Peso inválido (100 a 900).");
        }
        String est = "italic".equals(estilo) ? "italic" : "normal";
        byte[] conteudo;
        try {
            conteudo = arquivo == null ? new byte[0] : arquivo.getBytes();
        } catch (IOException e) {
            throw new NegocioException("ARQUIVO_VAZIO", "Envie o arquivo da fonte.");
        }
        Arquivo a = arquivos.gravar(conteudo, "fonte-certificado", TipoUpload.FONTE, false);
        conferirFonte(conteudo, a.getContentType());
        FonteEnviada f = new FonteEnviada();
        f.setUnidadeId(unidadeId);
        f.setFamilia(nome);
        f.setPeso(peso);
        f.setEstilo(est);
        f.setArquivoId(a.getId());
        f.setLicencaAceitaPor(escopo.usuarioLogado().getId());
        f.setLicencaAceitaEm(LocalDateTime.now());
        try {
            repository.saveAndFlush(f);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new NegocioException("FONTE_DUPLICADA", "Esta unidade já tem esta fonte neste peso e estilo.");
        }
        auditoria.registrar(ENTIDADE, f.getId(), AcaoAuditoria.CRIACAO, null,
                java.util.Map.of("familia", nome, "peso", peso, "estilo", est, "unidadeId", unidadeId,
                        "licencaAceita", true));
        return new FonteCertificadoDTO(f.getId(), nome, peso, est, false, "fonte:" + f.getId());
    }

    /** Desativa (templates ja salvos com a fonte passam a usar a Inter). */
    @Transactional
    public void excluir(Long id) {
        modelos.exigirEditorCertificados();
        FonteEnviada f = repository.findById(id).filter(FonteEnviada::isAtivo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Fonte", id));
        modelos.exigirEdicaoDe(unidades.findById(f.getUnidadeId()).orElseThrow());
        f.setAtivo(false);
        repository.save(f);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, java.util.Map.of("familia", f.getFamilia()), null);
    }

    /** TTF/OTF: precisa abrir, ter glifos e permitir embutir; WOFF/WOFF2 so pelo formato. */
    static void conferirFonte(byte[] conteudo, String tipo) {
        if (!"font/ttf".equals(tipo) && !"font/otf".equals(tipo)) {
            return;
        }
        try (TrueTypeFont f = "font/otf".equals(tipo) ? new OTFParser().parse(new RandomAccessReadBuffer(conteudo))
                : new TTFParser().parse(new RandomAccessReadBuffer(conteudo))) {
            if (f.getNumberOfGlyphs() < 10) {
                throw new NegocioException("FONTE_INVALIDA", "Este arquivo não parece uma fonte completa.");
            }
            OS2WindowsMetricsTable os2 = f.getOS2Windows();
            if (os2 != null && (os2.getFsType() & 0x000F) == OS2WindowsMetricsTable.FSTYPE_RESTRICTED) {
                throw new NegocioException("FONTE_RESTRITA",
                        "A licença desta fonte não permite embutir em PDF. Use outra fonte.");
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof NegocioException n) {
                throw n;
            }
            throw new NegocioException("FONTE_INVALIDA", "Não foi possível ler esta fonte.");
        }
    }
}
