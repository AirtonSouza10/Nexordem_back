package com.nexordem.mailing.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.entidade.Arquivo;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.MidiaDTO;
import com.nexordem.mailing.entidade.Midia;
import com.nexordem.mailing.repository.MidiaRepository;
import com.nexordem.service.ArquivoService;
import com.nexordem.service.AuditoriaService;

import lombok.RequiredArgsConstructor;

/** Biblioteca de imagens do mailing: upload com otimizacao e endereco publico absoluto. */
@Service
@RequiredArgsConstructor
public class MidiaService {

    static final long TAMANHO_MAXIMO = 10L * 1024 * 1024;
    private static final String ENTIDADE = "MailingMidia";

    private final MidiaRepository repository;
    private final ArquivoService arquivos;
    private final OtimizadorImagem otimizador;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;

    @Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    @Transactional(readOnly = true)
    public Page<MidiaDTO> listar(Long unidadeId, String termo, Pageable pageable) {
        acesso.exigir(unidadeId);
        String t = termo == null || termo.isBlank() ? null : "%" + termo.trim().toLowerCase() + "%";
        return repository.listar(unidadeId, t, pageable).map(this::toDTO);
    }

    @Transactional
    public MidiaDTO enviar(Long unidadeId, MultipartFile arquivo) {
        acesso.exigir(unidadeId);
        if (arquivo == null || arquivo.isEmpty()) {
            throw new NegocioException("ARQUIVO_VAZIO", "Envie uma imagem.");
        }
        if (arquivo.getSize() > TAMANHO_MAXIMO) {
            throw new NegocioException("ARQUIVO_GRANDE", "A imagem passa do limite de 10 MB.");
        }
        byte[] original;
        try {
            original = arquivo.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String tipoOriginal = tipo(original);
        if (tipoOriginal == null) {
            throw new NegocioException("TIPO_ARQUIVO_INVALIDO", "Envie uma imagem PNG, JPG ou WebP.");
        }
        OtimizadorImagem.Imagem img = otimizador.otimizar(original, tipoOriginal);
        String nome = nome(arquivo.getOriginalFilename(), img.contentType());
        Arquivo a = arquivos.gravar(img.conteudo(), nome, TipoUpload.IMAGEM, true);

        Midia m = new Midia();
        m.setUnidadeId(unidadeId);
        m.setArquivoId(a.getId());
        m.setNomeArquivo(nome);
        m.setLargura(img.largura());
        m.setAltura(img.altura());
        m.setTamanhoBytes(img.conteudo().length);
        m.setTipo(img.contentType());
        m.setCriadoPor(acesso.usuarioId());
        repository.saveAndFlush(m);
        return toDTO(m);
    }

    /** Tira da biblioteca. O arquivo continua publico: e-mails ja enviados ainda apontam para ele. */
    @Transactional
    public void excluir(Long id) {
        Midia m = repository.findByIdAndExcluidoEmIsNull(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Mídia", id));
        acesso.exigir(m.getUnidadeId());
        MidiaDTO antes = toDTO(m);
        m.setExcluidoEm(LocalDateTime.now());
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    MidiaDTO toDTO(Midia m) {
        return new MidiaDTO(m.getId(), m.getUnidadeId(), m.getNomeArquivo(), urlPublica(m), m.getLargura(),
                m.getAltura(), m.getTamanhoBytes(), m.getTipo(), m.getCriadoEm());
    }

    public String urlPublica(Midia m) {
        String base = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
        return base + ArquivoService.URL_PUBLICA + m.getArquivoId();
    }

    static String tipo(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W'
                && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    /** Nome sem caminho, com a extensao do formato final. */
    static String nome(String original, String contentType) {
        String n = original == null || original.isBlank() ? "imagem" : original.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[\\r\\n\"]", "").trim();
        int ponto = n.lastIndexOf('.');
        if (ponto > 0) {
            n = n.substring(0, ponto);
        }
        if (n.isBlank()) {
            n = "imagem";
        }
        if (n.length() > 180) {
            n = n.substring(0, 180);
        }
        return n + ("image/png".equals(contentType) ? ".png" : ".jpg");
    }
}
