package com.nexordem.certificado;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.ModeloCertificado;
import com.nexordem.enumerator.OrientacaoCertificado;
import com.nexordem.enumerator.TipoModeloCertificado;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.repository.ArquivoRepository;
import com.nexordem.service.ArquivoService;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Escolhe o gerador pelo tipo do modelo: HTML (OpenHTMLtoPDF) ou imagem de fundo com campos (PDFBox). */
@Component
@RequiredArgsConstructor
public class GeradorCertificado {

    /** O que e preciso do modelo para gerar (salvo ou ainda em edicao). */
    public record Modelo(TipoModeloCertificado tipo, OrientacaoCertificado orientacao, String html, String css,
            String verso, UUID fundoId, List<CampoPosicionado> campos) {
    }

    private final TemplateCertificado template;
    private final FundoCertificadoPdf fundo;
    private final ArquivoRepository arquivos;
    private final ArquivoService arquivoService;
    private final ObjectMapper json;

    public Modelo de(ModeloCertificado m) {
        return new Modelo(m.getTipo(), m.getOrientacao(), m.getHtmlConteudo(), m.getCssConteudo(), m.getVersoHtml(),
                m.getImagemFundo() == null ? null : m.getImagemFundo().getId(), lerCampos(m.getCamposPosicionados()));
    }

    public List<CampoPosicionado> lerCampos(String camposJson) {
        if (camposJson == null || camposJson.isBlank()) {
            return List.of();
        }
        return json.readValue(camposJson, new TypeReference<List<CampoPosicionado>>() {
        });
    }

    public String escreverCampos(List<CampoPosicionado> campos) {
        return campos == null || campos.isEmpty() ? null : json.writeValueAsString(campos);
    }

    public byte[] gerar(Modelo m, ContextoCertificado.Contexto ctx, boolean comVerso) {
        boolean temVerso = comVerso && m.verso() != null && !m.verso().isBlank();
        if (m.tipo() != TipoModeloCertificado.IMAGEM_FUNDO) {
            return template.pdf(new TemplateCertificado.Layout(m.html(), m.css(), m.verso(), m.orientacao()),
                    ctx.valores(), ctx.brutos(), temVerso);
        }
        if (m.fundoId() == null) {
            throw new NegocioException("FUNDO_OBRIGATORIO", "Envie a imagem de fundo do certificado.");
        }
        Arquivo a = arquivos.findById(m.fundoId())
                .orElseThrow(() -> new NegocioException("FUNDO_OBRIGATORIO", "Imagem de fundo não encontrada."));
        byte[] verso = temVerso
                ? template.pdf(new TemplateCertificado.Layout(m.verso(), m.css(), null, m.orientacao()), ctx.valores(),
                        ctx.brutos(), false)
                : null;
        Map<String, String> valores = new LinkedHashMap<>(ctx.valores());
        valores.put("certificado.texto", ctx.textoPuro());
        return fundo.gerar(new FundoCertificadoPdf.Dados(m.orientacao(),
                new FundoCertificadoPdf.Fundo(arquivoService.conteudo(a), a.getContentType()), m.campos(),
                t -> template.puro(t, valores), ctx.urlValidacao(), ctx.assinaturas(), verso, ctx.logotipos()));
    }
}
