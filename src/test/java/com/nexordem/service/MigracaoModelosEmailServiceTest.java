package com.nexordem.service;

import com.nexordem.EmpresasTeste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.nexordem.dto.RelatorioMigracaoEmailDTO;
import com.nexordem.dto.RelatorioMigracaoEmailDTO.Acao;
import com.nexordem.email.ContextoEmail;
import com.nexordem.email.MarcaEmail;
import com.nexordem.email.ResolvedorTemplateEmail;
import com.nexordem.email.TemplateEmail;
import com.nexordem.entidade.ModeloEmail;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.repository.ModeloEmailRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.variaveis.CatalogoVariaveis;
import com.nexordem.variaveis.ContextoVariaveis;
import com.nexordem.variaveis.VariavelRegistry;

/** Migracao dos modelos antigos: quem vira padrao, quem vira template comum e o relatorio sem gravar. */
class MigracaoModelosEmailServiceTest {

    private final ModeloEmailRepository modelos = mock(ModeloEmailRepository.class);
    private final TemplateMailingRepository templates = mock(TemplateMailingRepository.class);
    private final ContextoEmail contexto = mock(ContextoEmail.class);
    private final EscopoUnidadeService escopo = mock(EscopoUnidadeService.class);
    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final MigracaoModelosEmailService service = new MigracaoModelosEmailService(modelos, templates,
            new ResolvedorTemplateEmail(templates, modelos, new TemplateEmail()), contexto, new VariavelRegistry(null),
            escopo, auditoria);
    private final List<TemplateMailing> gravados = new ArrayList<>();
    private final AtomicLong ids = new AtomicLong(100);

    @BeforeEach
    void preparar() {
        Usuario u = new Usuario();
        u.setEmpresa(EmpresasTeste.oabdf());
        u.setId(1L);
        when(escopo.isSuperAdmin()).thenReturn(true);
        when(escopo.usuarioLogado()).thenReturn(u);
        when(templates.findByLegadoModeloId(any())).thenReturn(List.of());
        when(templates.padraoDaUnidade(any(), any())).thenReturn(Optional.empty());
        when(templates.padraoDoSistema(any())).thenReturn(Optional.empty());
        when(templates.saveAndFlush(any())).thenAnswer(i -> {
            TemplateMailing t = i.getArgument(0);
            t.setId(ids.incrementAndGet());
            gravados.add(t);
            return t;
        });
        Map<String, String> v = new LinkedHashMap<>(CatalogoVariaveis.exemplos(ContextoVariaveis.EVENTO_INSCRICAO));
        v.put("unidade.nome", "Subseção X");
        v.put("unidade.logoUrl", "https://exemplo/logo.png");
        Map<String, String> brutos = new LinkedHashMap<>();
        brutos.put("inscricao.qrcode", "<img src=\"cid:qrcode\" alt=\"QR code\">");
        brutos.put("inscricao.orientacao", "<p>Guarde o QR code.</p>");
        MarcaEmail.Marca marca = new MarcaEmail.Marca("Subseção X", "https://exemplo/logo.png", 150, 48, "Subseção X");
        brutos.put("unidade.logo", marca.img());
        when(contexto.ficticio(any(), any())).thenReturn(new ContextoEmail.Contexto(v, brutos, marca));
    }

    @Test
    void modeloEmUsoDaUnidadeViraPadraoEmCadaEmailQueEleCobre() {
        ModeloEmail m = modelo(1L, unidade(2L), FinalidadeEmail.INSCRICAO_RECEBIDA, true, "2026-01-02T10:00");
        when(modelos.paraMigrar()).thenReturn(List.of(m));

        RelatorioMigracaoEmailDTO r = service.executar();

        List<FinalidadeEmailEvento> cobertas = MigracaoModelosEmailService.alvos(FinalidadeEmail.INSCRICAO_RECEBIDA);
        assertThat(cobertas).hasSizeGreaterThan(1);
        assertThat(gravados).hasSize(cobertas.size()).allSatisfy(t -> {
            assertThat(t.isPadrao()).isTrue();
            assertThat(t.getUnidadeId()).isEqualTo(2L);
            assertThat(t.getEscopo()).isEqualTo(EscopoTemplate.EVENTO_TRANSACIONAL);
            assertThat(t.getLegadoModeloId()).isEqualTo(1L);
            assertThat(t.getMjml()).contains("Olá, {{participante.primeiroNome}}");
        });
        assertThat(gravados).extracting(TemplateMailing::getFinalidade).containsExactlyElementsOf(cobertas);
        RelatorioMigracaoEmailDTO.Item item = r.itens().get(0);
        assertThat(item.acao()).isEqualTo(Acao.MIGRAR);
        assertThat(item.padrao()).isTrue();
        assertThat(item.diferencas()).as("o e-mail sai igual").isEmpty();
        assertThat(item.identico()).isTrue();
        assertThat(m.isMigrado()).isTrue();
        assertThat(m.getTemplateId()).isEqualTo(gravados.get(0).getId());
        assertThat(r.migrados()).isEqualTo(1);
    }

    @Test
    void simulacaoNaoGrava() {
        ModeloEmail m = modelo(1L, unidade(2L), FinalidadeEmail.LEMBRETE, true, "2026-01-02T10:00");
        when(modelos.paraMigrar()).thenReturn(List.of(m));

        RelatorioMigracaoEmailDTO r = service.simular();

        assertThat(r.simulacao()).isTrue();
        assertThat(r.aMigrar()).isEqualTo(1);
        assertThat(r.itens().get(0).finalidades()).containsExactly("LEMBRETE");
        verify(templates, never()).saveAndFlush(any());
        verify(modelos, never()).saveAndFlush(any());
        assertThat(m.isMigrado()).isFalse();
    }

    @Test
    void modeloAntigoOuInativoViraTemplateComumEUnidadeComPadraoNaoPerdeOPadrao() {
        Unidade u = unidade(2L);
        ModeloEmail recente = modelo(1L, u, FinalidadeEmail.LEMBRETE, true, "2026-03-01T10:00");
        ModeloEmail antigo = modelo(2L, u, FinalidadeEmail.LEMBRETE, true, "2025-01-01T10:00");
        ModeloEmail inativo = modelo(3L, u, FinalidadeEmail.LEMBRETE, false, "2026-04-01T10:00");
        when(modelos.paraMigrar()).thenReturn(List.of(recente, antigo, inativo));

        RelatorioMigracaoEmailDTO r = service.executar();

        assertThat(r.itens()).extracting(RelatorioMigracaoEmailDTO.Item::padrao).containsExactly(true, false, false);
        assertThat(gravados).filteredOn(TemplateMailing::isPadrao).hasSize(1)
                .allSatisfy(t -> assertThat(t.getLegadoModeloId()).isEqualTo(1L));
        assertThat(gravados).filteredOn(t -> t.getLegadoModeloId() == 3L).allSatisfy(t -> assertThat(t.isAtivo()).isFalse());

        // a unidade ja tinha um padrao proprio para o lembrete: o modelo antigo nao o substitui
        gravados.clear();
        TemplateMailing padrao = new TemplateMailing();
        padrao.setId(50L);
        when(templates.padraoDaUnidade(5L, FinalidadeEmailEvento.LEMBRETE)).thenReturn(Optional.of(padrao));
        ModeloEmail outro = modelo(9L, unidade(5L), FinalidadeEmail.LEMBRETE, true, "2026-03-01T10:00");
        when(modelos.paraMigrar()).thenReturn(List.of(outro));
        service.executar();
        assertThat(gravados).hasSize(1).allSatisfy(t -> assertThat(t.isPadrao()).isFalse());
    }

    @Test
    void comunicadoViraDivulgacaoEJaMigradoNaoDuplica() {
        ModeloEmail comunicado = modelo(1L, unidade(2L), FinalidadeEmail.COMUNICADO, true, "2026-01-02T10:00");
        ModeloEmail migrado = modelo(2L, unidade(2L), FinalidadeEmail.LEMBRETE, true, "2026-01-02T10:00");
        migrado.setMigradoEm(LocalDateTime.now());
        when(modelos.paraMigrar()).thenReturn(List.of(comunicado, migrado));

        RelatorioMigracaoEmailDTO r = service.executar();

        assertThat(gravados).hasSize(1).first().satisfies(t -> {
            assertThat(t.getEscopo()).isEqualTo(EscopoTemplate.EVENTO_DIVULGACAO);
            assertThat(t.getFinalidade()).isEqualTo(FinalidadeEmailEvento.COMUNICADO_PARTICIPANTES);
            assertThat(t.isPadrao()).isFalse();
        });
        assertThat(r.itens()).extracting(RelatorioMigracaoEmailDTO.Item::acao).containsExactly(Acao.MIGRAR,
                Acao.JA_MIGRADO);
        assertThat(r.jaMigrados()).isEqualTo(1);
    }

    @Test
    void modeloVisualLevaOEstadoDoEditor() {
        ModeloEmail m = modelo(1L, null, FinalidadeEmail.CERTIFICADO, true, "2026-01-02T10:00");
        m.setVisual(true);
        m.setEditorJson("{\"pages\":[]}");
        m.setCorpoHtml("<html><body><p>Olá, {{participante.primeiroNome}}!</p></body></html>");
        when(modelos.paraMigrar()).thenReturn(List.of(m));

        service.executar();

        assertThat(gravados).hasSize(1).first().satisfies(t -> {
            assertThat(t.getUnidadeId()).isNull();
            assertThat(t.getConteudoJson()).isEqualTo("{\"pages\":[]}");
            assertThat(t.getHtmlCompilado()).isEqualTo(m.getCorpoHtml());
            assertThat(t.isPadrao()).as("padrão do sistema").isTrue();
        });
    }

    private static Unidade unidade(Long id) {
        Unidade u = new Unidade();
        u.setId(id);
        u.setNome("Subseção X");
        return u;
    }

    private static ModeloEmail modelo(Long id, Unidade u, FinalidadeEmail f, boolean ativo, String atualizado) {
        ModeloEmail m = new ModeloEmail();
        m.setId(id);
        m.setUnidade(u);
        m.setNome("Modelo " + id);
        m.setFinalidade(f);
        m.setAssunto("Aviso: {{evento.titulo}}");
        m.setCorpoHtml("<p>Olá, {{participante.primeiroNome}}!</p><p>Seu evento {{evento.titulo}} começa em "
                + "{{evento.dataInicio}}.</p>{{#evento.endereco}}<p>Endereço: {{evento.endereco}}</p>{{/evento.endereco}}");
        m.setAtivo(ativo);
        m.setAtualizadoEm(LocalDateTime.parse(atualizado));
        return m;
    }
}
