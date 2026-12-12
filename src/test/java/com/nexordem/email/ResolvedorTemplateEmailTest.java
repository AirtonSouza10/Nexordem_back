package com.nexordem.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.nexordem.entidade.ModeloEmail;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.enumerator.OrigemTemplateEmail;
import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.repository.ModeloEmailRepository;

/** Ordem da escolha do template dos e-mails do evento: evento, unidade, sistema e modelo antigo. */
class ResolvedorTemplateEmailTest {

    private static final FinalidadeEmailEvento F = FinalidadeEmailEvento.CONFIRMACAO_INSCRICAO;

    private final TemplateMailingRepository templates = mock(TemplateMailingRepository.class);
    private final ModeloEmailRepository modelos = mock(ModeloEmailRepository.class);
    private final ResolvedorTemplateEmail resolvedor = new ResolvedorTemplateEmail(templates, modelos,
            new TemplateEmail());

    @BeforeEach
    void vazio() {
        when(templates.findFirstByEventoIdAndFinalidadeAndAtivoTrue(any(), any())).thenReturn(Optional.empty());
        when(templates.padraoDaUnidade(any(), any())).thenReturn(Optional.empty());
        when(templates.padraoDoSistema(any())).thenReturn(Optional.empty());
        when(modelos.ativosPara(any(), any())).thenReturn(List.of());
    }

    @Test
    void personalizadoDoEventoVemPrimeiro() {
        when(templates.findFirstByEventoIdAndFinalidadeAndAtivoTrue(10L, F)).thenReturn(Optional.of(template(1L)));
        when(templates.padraoDaUnidade(2L, F)).thenReturn(Optional.of(template(2L)));
        when(templates.padraoDoSistema(F)).thenReturn(Optional.of(template(3L)));
        var r = resolvedor.resolver(10L, 2L, F).orElseThrow();
        assertThat(r.origem()).isEqualTo(OrigemTemplateEmail.EVENTO);
        assertThat(r.id()).isEqualTo(1L);
    }

    @Test
    void semPersonalizadoUsaOPadraoDaUnidadeDepoisODoSistema() {
        when(templates.padraoDaUnidade(2L, F)).thenReturn(Optional.of(template(2L)));
        when(templates.padraoDoSistema(F)).thenReturn(Optional.of(template(3L)));
        assertThat(resolvedor.resolver(10L, 2L, F).orElseThrow().origem()).isEqualTo(OrigemTemplateEmail.UNIDADE);
        // outra unidade, sem padrao proprio
        assertThat(resolvedor.resolver(11L, 5L, F).orElseThrow().origem()).isEqualTo(OrigemTemplateEmail.SISTEMA);
    }

    @Test
    void semTemplateCaiNoModeloAntigoDaFinalidadeEquivalente() {
        ModeloEmail m = new ModeloEmail();
        m.setId(7L);
        m.setNome("Confirmação");
        when(modelos.ativosPara(FinalidadeEmail.CONFIRMACAO_INSCRICAO, 2L)).thenReturn(List.of(m));
        var r = resolvedor.resolver(10L, 2L, F).orElseThrow();
        assertThat(r.origem()).isEqualTo(OrigemTemplateEmail.LEGADO);
        assertThat(r.modelo()).isSameAs(m);
        // pagamento pendente e lista de espera herdam o antigo "inscricao recebida"
        when(modelos.ativosPara(FinalidadeEmail.INSCRICAO_RECEBIDA, 2L)).thenReturn(List.of(m));
        assertThat(resolvedor.resolver(10L, 2L, FinalidadeEmailEvento.LISTA_ESPERA)).isPresent();
    }

    @Test
    void modeloAntigoDaUnidadeValeMaisQueOPadraoDoSistema() {
        ModeloEmail daUnidade = new ModeloEmail();
        daUnidade.setId(8L);
        daUnidade.setUnidade(new com.nexordem.entidade.Unidade());
        when(modelos.ativosPara(FinalidadeEmail.CONFIRMACAO_INSCRICAO, 2L)).thenReturn(List.of(daUnidade));
        when(templates.padraoDoSistema(F)).thenReturn(Optional.of(template(3L)));
        assertThat(resolvedor.resolver(10L, 2L, F).orElseThrow().modelo()).isSameAs(daUnidade);
        // o modelo antigo do sistema perde para o padrao novo do sistema
        ModeloEmail doSistema = new ModeloEmail();
        when(modelos.ativosPara(FinalidadeEmail.CONFIRMACAO_INSCRICAO, 5L)).thenReturn(List.of(doSistema));
        assertThat(resolvedor.resolver(11L, 5L, F).orElseThrow().origem()).isEqualTo(OrigemTemplateEmail.SISTEMA);
    }

    @Test
    void finalidadesManuaisNaoHerdamOModeloDeComunicado() {
        assertThat(resolvedor.resolver(10L, 2L, FinalidadeEmailEvento.COMUNICADO_PARTICIPANTES)).isEmpty();
        verify(modelos, never()).ativosPara(any(), any());
    }

    @Test
    void renderizaTemplateComPreHeaderRodapeTransacionalEAssuntoPadrao() {
        TemplateMailing t = template(1L);
        t.setPreHeader("Até {{evento.dataInicio | data:\"dd/MM\"}}");
        t.setHtmlCompilado("<html><body><p>Oi {{participante.primeiroNome}}</p>{{inscricao.qrcode}}"
                + "<div class=\"nx-rodape\"><p><a href=\"{{link.descadastro}}\">Descadastrar</a></p></div>"
                + "</body></html>");
        Map<String, String> valores = new LinkedHashMap<>();
        valores.put("participante.primeiroNome", "Ana");
        valores.put("evento.titulo", "Congresso");
        valores.put("evento.dataInicio", "7 de dezembro de 2026");
        valores.put("evento.dataInicio@bruto", "2026-12-07T09:00");
        valores.put("unidade.nome", "Ceilândia");
        Map<String, String> brutos = Map.of("inscricao.qrcode", "<img src=\"cid:qrcode\">");
        var pronto = resolvedor.renderizar(new ResolvedorTemplateEmail.Resolucao(OrigemTemplateEmail.SISTEMA, t, null),
                new ContextoEmail.Contexto(valores, brutos, null));
        assertThat(pronto.assunto()).isEqualTo("Inscrição confirmada · Congresso");
        assertThat(pronto.html()).contains("Oi Ana").contains("cid:qrcode").contains("Até 07/12")
                .contains("por causa da sua inscrição").doesNotContain("Descadastrar");
    }

    @Test
    void modeloSimplesViraDocumentoDoEditorComOsMesmosTextos() {
        var d = ResolvedorTemplateEmail.documentoDoModeloSimples("<p>Olá {{participante.primeiroNome}}</p>");
        assertThat(d.mjml()).startsWith("<mjml>").contains("<p>Olá {{participante.primeiroNome}}</p>")
                .contains("{{unidade.logoUrl}}").doesNotContain("link.descadastro");
        assertThat(d.html()).contains("<p>Olá {{participante.primeiroNome}}</p>").contains("src=\"{{unidade.logoUrl}}\"");
    }

    private static TemplateMailing template(Long id) {
        TemplateMailing t = new TemplateMailing();
        t.setId(id);
        t.setNome("T" + id);
        t.setEscopo(EscopoTemplate.EVENTO_TRANSACIONAL);
        t.setFinalidade(F);
        t.setHtmlCompilado("<html><body></body></html>");
        return t;
    }
}
