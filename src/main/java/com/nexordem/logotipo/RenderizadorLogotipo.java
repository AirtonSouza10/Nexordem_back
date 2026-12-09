package com.nexordem.logotipo;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.apache.batik.transcoder.SVGAbstractTranscoder;
import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.PNGTranscoder;
import org.springframework.stereotype.Component;

import com.nexordem.exceptions.NegocioException;

/**
 * Gera o PNG em alta resolucao usado em PDF e e-mail e le as dimensoes de imagens raster.
 * SVG -> PNG com Batik (sem scripts e sem recursos externos; o SVG ja chega sanitizado).
 */
@Component
public class RenderizadorLogotipo {

    /** Largura do PNG gerado a partir do SVG (nitido na impressao de certificados). */
    public static final float LARGURA_PNG = 2000f;

    public record Imagem(byte[] png, int largura, int altura) {
    }

    public Imagem svgParaPng(byte[] svgSanitizado) {
        PNGTranscoder t = new PNGTranscoder() {
            @Override
            protected org.apache.batik.bridge.UserAgent createUserAgent() {
                return new SVGAbstractTranscoderUserAgent() {
                    @Override
                    public org.apache.batik.bridge.ExternalResourceSecurity getExternalResourceSecurity(
                            org.apache.batik.util.ParsedURL resourceURL, org.apache.batik.util.ParsedURL docURL) {
                        return new org.apache.batik.bridge.NoLoadExternalResourceSecurity();
                    }

                    @Override
                    public org.apache.batik.bridge.ScriptSecurity getScriptSecurity(String scriptType,
                            org.apache.batik.util.ParsedURL scriptURL, org.apache.batik.util.ParsedURL docURL) {
                        return new org.apache.batik.bridge.NoLoadScriptSecurity(scriptType);
                    }
                };
            }
        };
        t.addTranscodingHint(SVGAbstractTranscoder.KEY_WIDTH, LARGURA_PNG);
        t.addTranscodingHint(SVGAbstractTranscoder.KEY_EXECUTE_ONLOAD, Boolean.FALSE);
        t.addTranscodingHint(SVGAbstractTranscoder.KEY_ALLOW_EXTERNAL_RESOURCES, Boolean.FALSE);
        try {
            ByteArrayOutputStream saida = new ByteArrayOutputStream();
            t.transcode(new TranscoderInput(new ByteArrayInputStream(svgSanitizado)), new TranscoderOutput(saida));
            byte[] png = saida.toByteArray();
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
            return new Imagem(png, img.getWidth(), img.getHeight());
        } catch (Exception e) {
            throw new NegocioException("SVG_NAO_RENDERIZA",
                    "Não foi possível converter o SVG em imagem. Verifique se ele abre corretamente no navegador.");
        }
    }

    /** Le PNG, JPG ou WEBP. */
    public BufferedImage lerRaster(byte[] conteudo) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(conteudo));
            if (img == null) {
                throw new NegocioException("IMAGEM_INVALIDA", "Não foi possível ler a imagem enviada.");
            }
            return img;
        } catch (IOException e) {
            throw new NegocioException("IMAGEM_INVALIDA", "Não foi possível ler a imagem enviada.");
        }
    }

    public byte[] paraPng(BufferedImage img) {
        try {
            ByteArrayOutputStream saida = new ByteArrayOutputStream();
            ImageIO.write(img, "png", saida);
            return saida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
