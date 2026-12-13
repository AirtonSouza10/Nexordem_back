package com.nexordem.email;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.nexordem.entidade.Evento;
import com.nexordem.entidade.ModeloEmail;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.enumerator.OrigemTemplateEmail;
import com.nexordem.mailing.email.ModeloVisualEvento;
import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.mailing.service.EditorEmailService;
import com.nexordem.repository.ModeloEmailRepository;
import com.nexordem.variaveis.Condicoes;
import com.nexordem.variaveis.MotorVariaveis;

import lombok.RequiredArgsConstructor;

/**
 * Escolhe o template de um e-mail do evento, nesta ordem: o personalizado do evento; o padrao da unidade
 * organizadora; o modelo antigo (ModeloEmail) que a propria unidade criou; o padrao do sistema; o modelo antigo
 * do sistema. Tambem
 * renderiza o escolhido com os dados de uma inscricao.
 */
@Component
@RequiredArgsConstructor
public class ResolvedorTemplateEmail {

    private final TemplateMailingRepository templates;
    private final ModeloEmailRepository modelos;
    private final TemplateEmail templateEmail;

    /** O template escolhido: um TemplateMailing ou, na origem LEGADO, um ModeloEmail. */
    public record Resolucao(OrigemTemplateEmail origem, TemplateMailing template, ModeloEmail modelo) {

        public Long id() {
            return template != null ? template.getId() : modelo.getId();
        }

        public String nome() {
            return template != null ? template.getNome() : modelo.getNome();
        }

        public String assunto() {
            return template != null ? template.getAssunto() : modelo.getAssunto();
        }
    }

    /** E-mail pronto: assunto e corpo com as variaveis preenchidas. */
    public record Renderizado(String assunto, String html) {
    }

    public Optional<Resolucao> resolver(Evento evento, FinalidadeEmailEvento finalidade) {
        Long unidadeId = evento.getUnidade() == null ? null : evento.getUnidade().getId();
        return resolver(evento.getId(), unidadeId, finalidade);
    }

    public Optional<Resolucao> resolver(Long eventoId, Long unidadeId, FinalidadeEmailEvento finalidade) {
        if (eventoId != null) {
            Optional<TemplateMailing> doEvento = templates.findFirstByEventoIdAndFinalidadeAndAtivoTrue(eventoId,
                    finalidade);
            if (doEvento.isPresent()) {
                return Optional.of(new Resolucao(OrigemTemplateEmail.EVENTO, doEvento.get(), null));
            }
        }
        if (unidadeId != null) {
            Optional<TemplateMailing> daUnidade = templates.padraoDaUnidade(unidadeId, finalidade);
            if (daUnidade.isPresent()) {
                return Optional.of(new Resolucao(OrigemTemplateEmail.UNIDADE, daUnidade.get(), null));
            }
        }
        // modelo antigo alterado pela unidade vale mais que o padrao do sistema (nao perde o que a unidade fez)
        List<ModeloEmail> antigos = temLegado(finalidade) ? modelos.ativosPara(finalidade.legado(), unidadeId)
                : List.of();
        if (!antigos.isEmpty() && antigos.get(0).getUnidade() != null) {
            return Optional.of(new Resolucao(OrigemTemplateEmail.LEGADO, null, antigos.get(0)));
        }
        // padrao geral da empresa da unidade e, sem ele, o de fabrica
        Optional<TemplateMailing> doSistema = templates.padroesGerais(unidadeId, finalidade).stream().findFirst();
        if (doSistema.isPresent()) {
            return Optional.of(new Resolucao(OrigemTemplateEmail.SISTEMA, doSistema.get(), null));
        }
        return antigos.isEmpty() ? Optional.empty()
                : Optional.of(new Resolucao(OrigemTemplateEmail.LEGADO, null, antigos.get(0)));
    }

    /**
     * Finalidades novas sem modelo antigo equivalente: o envio manual de comunicados e convites tem fluxo proprio,
     * entao nao herdam o modelo de comunicado.
     */
    public static boolean temLegado(FinalidadeEmailEvento f) {
        return f != FinalidadeEmailEvento.COMUNICADO_PARTICIPANTES && f != FinalidadeEmailEvento.CONVITE_PALESTRANTE;
    }

    public Renderizado renderizar(Resolucao r, ContextoEmail.Contexto ctx) {
        if (r.template() != null) {
            TemplateMailing t = r.template();
            return renderizarTemplate(t.getAssunto(), t.getPreHeader(), t.getHtmlCompilado(), t.getFinalidade(), ctx);
        }
        ModeloEmail m = r.modelo();
        String corpo = m.isVisual() ? ModeloVisualEvento.renderizar(m.getCorpoHtml(), ctx.valores(), ctx.brutos())
                : templateEmail.corpo(m.getCorpoHtml(), ctx.valores(), ctx.brutos(), ctx.marca());
        return new Renderizado(templateEmail.assunto(m.getAssunto(), ctx.valores()), corpo);
    }

    /** Template do editor (salvo ou ainda em edicao): documento completo, pre-header e rodape transacional. */
    public static Renderizado renderizarTemplate(String assunto, String preHeader, String html,
            FinalidadeEmailEvento finalidade, ContextoEmail.Contexto ctx) {
        String corpo = ModeloVisualEvento.renderizar(html, ctx.valores(), ctx.brutos());
        corpo = EditorEmailService.inserirPreHeader(corpo,
                MotorVariaveis.texto(Condicoes.secoes(preHeader, ctx.valores(), ctx.brutos()), ctx.valores()));
        String a = assunto == null || assunto.isBlank() ? assuntoPadrao(finalidade) : assunto;
        String pronto = MotorVariaveis.texto(Condicoes.secoes(a, ctx.valores(), ctx.brutos()), ctx.valores());
        return new Renderizado(pronto.length() > 250 ? pronto.substring(0, 250) : pronto, corpo);
    }

    /** Assunto usado quando o template nao tem um. */
    public static String assuntoPadrao(FinalidadeEmailEvento f) {
        return (f == null ? "Aviso" : f.rotulo()) + " · {{evento.titulo}}";
    }

    /**
     * Ponto de partida do "Personalizar para este evento" a partir de um modelo antigo simples: o texto vai para
     * um documento do editor (MJML) com o mesmo visual do layout padrao. O HTML ja vale para envio ate a primeira
     * gravacao no editor, que o recompila.
     */
    public static Documento documentoDoModeloSimples(String corpoHtml) {
        String corpo = corpoHtml == null ? "" : corpoHtml;
        String fonte = "Inter, -apple-system, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif";
        String mjml = """
                <mjml>
                  <mj-head>
                    <mj-attributes><mj-all font-family="%1$s"></mj-all></mj-attributes>
                    <mj-style>a { color: #0e7c70; }</mj-style>
                  </mj-head>
                  <mj-body width="600px" background-color="#f4f6fa">
                    <mj-section padding="20px 0 0"><mj-column><mj-spacer height="4px" container-background-color="#12a594"></mj-spacer></mj-column></mj-section>
                    <mj-section background-color="#ffffff" padding="20px 16px 8px">
                      <mj-column><mj-image css-class="nx-logo" src="{{unidade.logoUrl}}" alt="{{unidade.nome}}" width="150px" align="left" padding="8px 25px"></mj-image></mj-column>
                    </mj-section>
                    <mj-section background-color="#ffffff" padding="8px 16px 28px"><mj-column><mj-text css-class="nx-editavel" font-size="15px" line-height="1.6" color="#111827">%2$s</mj-text></mj-column></mj-section>
                    <mj-section css-class="nx-rodape" background-color="#f4f6fa" padding="16px 0 28px">
                      <mj-column>
                        <mj-text align="center" font-size="12px" line-height="1.6" color="#5b6475"><strong style="color:#0b1b3f;">{{unidade.nome}}</strong><br>Você recebeu este e-mail por causa da sua inscrição em um evento da {{unidade.nome}}.</mj-text>
                      </mj-column>
                    </mj-section>
                  </mj-body>
                </mjml>
                """.formatted(fonte, corpo);
        MarcaEmail.Marca marca = new MarcaEmail.Marca("{{unidade.nome}}", "{{unidade.logoUrl}}", 150, 48,
                "{{unidade.nome}}");
        String logo = "<img src=\"{{unidade.logoUrl}}\" width=\"150\" alt=\"{{unidade.nome}}\""
                + " style=\"display:block;border:0;outline:none;text-decoration:none;height:auto;width:150px;max-width:100%;\">";
        String html = TemplateEmail.layout(corpo, marca, false).replace(marca.img(), logo);
        return new Documento(mjml, html);
    }

    public record Documento(String mjml, String html) {
    }
}
