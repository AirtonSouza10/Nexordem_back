package com.nexordem.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.armazenamento.ArmazenamentoArquivos;
import com.nexordem.entidade.Arquivo;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.ArquivoRepository;
import com.nexordem.security.UsuarioLogadoUtil;

import lombok.RequiredArgsConstructor;

/**
 * Recebe uploads: confere o tipo real pelo conteudo (nao confia na extensao), o tamanho,
 * calcula o SHA-256 e grava no storage.
 */
@Service
@RequiredArgsConstructor
public class ArquivoService {

    public static final String URL_PUBLICA = "/api/v1/publico/arquivos/";

    private final ArquivoRepository repository;
    private final ArmazenamentoArquivos armazenamento;

    @Transactional
    public Arquivo receber(MultipartFile arquivo, TipoUpload tipo, boolean publico) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new NegocioException("ARQUIVO_VAZIO", "Envie um arquivo.");
        }
        byte[] conteudo;
        try {
            conteudo = arquivo.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return gravar(conteudo, arquivo.getOriginalFilename(), tipo, publico);
    }

    @Transactional
    public Arquivo gravar(byte[] conteudo, String nomeOriginal, TipoUpload tipo, boolean publico) {
        String contentType = detectarTipo(conteudo);
        if (contentType == null || !tipo.aceita(contentType)) {
            throw new NegocioException("TIPO_ARQUIVO_INVALIDO", switch (tipo) {
                case IMAGEM -> "Envie uma imagem PNG, JPG ou WebP.";
                case PDF -> "Envie um arquivo PDF.";
                case IMAGEM_OU_PDF -> "Envie uma imagem (PNG, JPG ou WebP) ou um PDF.";
                case LOGOTIPO -> "Envie um logotipo SVG, PNG, JPG ou WebP.";
                case FONTE -> "Envie uma fonte TTF, OTF, WOFF ou WOFF2.";
            });
        }
        long maximo = TipoUpload.tamanhoMaximo(contentType);
        if (conteudo.length > maximo) {
            throw new NegocioException("ARQUIVO_GRANDE",
                    "O arquivo passa do limite de " + (maximo / (1024 * 1024)) + " MB.");
        }
        UUID id = UUID.randomUUID();
        LocalDate hoje = LocalDate.now();
        String chave = "%d/%02d/%s%s".formatted(hoje.getYear(), hoje.getMonthValue(), id, extensao(contentType));
        armazenamento.gravar(chave, conteudo);

        Arquivo a = new Arquivo();
        a.setId(id);
        a.setNomeOriginal(limparNome(nomeOriginal, contentType));
        a.setContentType(contentType);
        a.setTamanho(conteudo.length);
        a.setChave(chave);
        a.setHashSha256(sha256(conteudo));
        a.setPublico(publico);
        a.setCriadoPor(usuarioIdOuNulo());
        return repository.save(a);
    }

    @Transactional(readOnly = true)
    public Arquivo buscar(UUID id) {
        return repository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Arquivo", id));
    }

    /** Arquivo publico (banner, foto). Os privados nunca saem por aqui. */
    @Transactional(readOnly = true)
    public Arquivo buscarPublico(UUID id) {
        Arquivo a = buscar(id);
        if (!a.isPublico()) {
            throw new RecursoNaoEncontradoException("Arquivo", id);
        }
        return a;
    }

    public byte[] conteudo(Arquivo arquivo) {
        return armazenamento.ler(arquivo.getChave());
    }

    /** Conteudo pela chave de armazenamento (quando a entidade ja saiu da transacao). */
    public byte[] conteudo(String chave) {
        return armazenamento.ler(chave);
    }

    public static String urlPublica(Arquivo a) {
        return a == null ? null : URL_PUBLICA + a.getId();
    }

    public static String sha256(byte[] conteudo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Tipo real pelos primeiros bytes (assinatura do formato). */
    static String detectarTipo(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E'
                && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        if (b.length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-') {
            return "application/pdf";
        }
        if (pareceSvg(b)) {
            return "image/svg+xml";
        }
        if (b.length >= 4) {
            int m = ((b[0] & 0xFF) << 24) | ((b[1] & 0xFF) << 16) | ((b[2] & 0xFF) << 8) | (b[3] & 0xFF);
            if (m == 0x00010000 || m == 0x74727565) {
                return "font/ttf";
            }
            if (m == 0x4F54544F) {
                return "font/otf";
            }
            if (m == 0x774F4646) {
                return "font/woff";
            }
            if (m == 0x774F4632) {
                return "font/woff2";
            }
        }
        return null;
    }

    /** Texto XML cujo primeiro elemento e &lt;svg (apos BOM, espacos, declaracao XML e comentarios). */
    static boolean pareceSvg(byte[] b) {
        String inicio = new String(b, 0, Math.min(b.length, 2048), java.nio.charset.StandardCharsets.UTF_8)
                .replace("\uFEFF", "");
        inicio = inicio.replaceFirst("(?s)^\\s*(<\\?xml[^>]*\\?>)?\\s*(<!--.*?-->\\s*)*", "");
        return inicio.startsWith("<svg");
    }

    private static String extensao(String contentType) {
        return switch (contentType) {
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            case "image/webp" -> ".webp";
            case "application/pdf" -> ".pdf";
            case "image/svg+xml" -> ".svg";
            case "font/ttf" -> ".ttf";
            case "font/otf" -> ".otf";
            case "font/woff" -> ".woff";
            case "font/woff2" -> ".woff2";
            default -> "";
        };
    }

    private static String limparNome(String nome, String contentType) {
        if (nome == null || nome.isBlank()) {
            return "arquivo" + extensao(contentType);
        }
        String n = nome.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[\\r\\n\"]", "").trim();
        return n.length() > 200 ? n.substring(n.length() - 200) : n;
    }

    private static Long usuarioIdOuNulo() {
        try {
            return UsuarioLogadoUtil.getUsuarioLogado().getId();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
