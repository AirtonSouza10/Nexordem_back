package com.nexordem.mailing.service;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import org.springframework.stereotype.Component;

import com.nexordem.exceptions.NegocioException;

/**
 * Prepara as imagens do mailing para e-mail: no maximo 1200px de largura, JPEG (qualidade 82%) quando a imagem
 * e opaca e PNG quando tem transparencia. WebP vira JPEG/PNG (o Outlook nao mostra WebP). Se a imagem ja estava
 * pequena e o arquivo original e menor que o recomprimido, fica o original.
 */
@Component
public class OtimizadorImagem {

    public static final int LARGURA_MAXIMA = 1200;
    /** Protecao contra "bombas" de descompressao (imagem pequena em bytes e gigante em pixels). */
    static final long PIXELS_MAXIMOS = 40_000_000L;
    private static final float QUALIDADE_JPEG = 0.82f;

    public record Imagem(byte[] conteudo, String contentType, int largura, int altura) {
    }

    public Imagem otimizar(byte[] original, String contentType) {
        BufferedImage img = ler(original);
        int largura = img.getWidth();
        int altura = img.getHeight();
        boolean reduzir = largura > LARGURA_MAXIMA;
        if (reduzir) {
            altura = Math.max(1, Math.round(altura * (LARGURA_MAXIMA / (float) largura)));
            largura = LARGURA_MAXIMA;
            img = redimensionar(img, largura, altura);
        }
        boolean transparente = temTransparencia(img);
        byte[] saida = transparente ? png(img) : jpeg(img);
        String tipo = transparente ? "image/png" : "image/jpeg";
        boolean originalServe = !reduzir && ("image/png".equals(contentType) || "image/jpeg".equals(contentType));
        if (originalServe && original.length <= saida.length) {
            return new Imagem(original, contentType, largura, altura);
        }
        return new Imagem(saida, tipo, largura, altura);
    }

    private static BufferedImage ler(byte[] conteudo) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(conteudo))) {
            Iterator<ImageReader> leitores = ImageIO.getImageReaders(in);
            if (in == null || !leitores.hasNext()) {
                throw invalida();
            }
            ImageReader leitor = leitores.next();
            try {
                leitor.setInput(in, true, true);
                long pixels = (long) leitor.getWidth(0) * leitor.getHeight(0);
                if (pixels > PIXELS_MAXIMOS) {
                    throw new NegocioException("IMAGEM_GRANDE",
                            "A imagem tem resolução grande demais. Reduza para no máximo 6000 × 6000 pixels.");
                }
                BufferedImage img = leitor.read(0);
                if (img == null) {
                    throw invalida();
                }
                return img;
            } finally {
                leitor.dispose();
            }
        } catch (IOException e) {
            throw invalida();
        }
    }

    private static NegocioException invalida() {
        return new NegocioException("IMAGEM_INVALIDA", "Não foi possível ler a imagem. Envie um PNG, JPG ou WebP.");
    }

    /** Reducao em etapas (metade por vez) com interpolacao bicubica: fica nitido sem serrilhado. */
    static BufferedImage redimensionar(BufferedImage origem, int largura, int altura) {
        BufferedImage atual = comAlfa(origem);
        int w = atual.getWidth();
        int h = atual.getHeight();
        do {
            w = Math.max(largura, w / 2);
            h = Math.max(altura, h / 2);
            BufferedImage passo = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = passo.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(atual, 0, 0, w, h, null);
            g.dispose();
            atual = passo;
        } while (w != largura || h != altura);
        return atual;
    }

    private static BufferedImage comAlfa(BufferedImage img) {
        if (img.getType() == BufferedImage.TYPE_INT_ARGB) {
            return img;
        }
        BufferedImage c = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = c.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();
        return c;
    }

    static boolean temTransparencia(BufferedImage img) {
        if (!img.getColorModel().hasAlpha()) {
            return false;
        }
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if ((img.getRGB(x, y) >>> 24) != 0xFF) {
                    return true;
                }
            }
        }
        return false;
    }

    private static byte[] png(BufferedImage img) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] jpeg(BufferedImage img) {
        // JPEG nao tem alfa: desenha sobre fundo branco
        BufferedImage rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
        g.drawImage(img, 0, 0, null);
        g.dispose();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam p = writer.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(QUALIDADE_JPEG);
            p.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            writer.write(null, new IIOImage(rgb, null, null), p);
            ios.flush();
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            writer.dispose();
        }
    }
}
