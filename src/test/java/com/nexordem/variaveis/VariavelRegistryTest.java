package com.nexordem.variaveis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.nexordem.certificado.TemplateCertificado;
import com.nexordem.email.TemplateEmail;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.variaveis.dto.VariaveisContextoDTO;
import com.nexordem.variaveis.dto.VariavelDTO;

/** Registro central: catalogo por contexto, menu agrupado e validacao do salvamento. */
class VariavelRegistryTest {

    private final ContatoRepository contatos = mock(ContatoRepository.class);
    private final VariavelRegistry registry = new VariavelRegistry(contatos);

    @Test
    void cadaContextoTemChavesUnicasEExemplos() {
        for (ContextoVariaveis c : ContextoVariaveis.values()) {
            List<DefinicaoVariavel> l = CatalogoVariaveis.de(c);
            assertThat(l).as(c.name()).isNotEmpty();
            Set<String> chaves = new HashSet<>();
            l.forEach(d -> assertThat(chaves.add(d.chave())).as(c + " " + d.chave()).isTrue());
            l.forEach(d -> assertThat(d.rotulo()).as(d.chave()).isNotBlank());
        }
    }

    @Test
    void variaveisBrutasDosMotoresEstaoMarcadas() {
        Set<String> email = new HashSet<>();
        CatalogoVariaveis.de(ContextoVariaveis.EVENTO_INSCRICAO).stream().filter(DefinicaoVariavel::bruta)
                .forEach(d -> email.add(d.chave()));
        assertThat(email).containsExactlyInAnyOrderElementsOf(TemplateEmail.BRUTAS);
        Set<String> cert = new HashSet<>();
        CatalogoVariaveis.de(ContextoVariaveis.CERTIFICADO).stream().filter(DefinicaoVariavel::bruta)
                .forEach(d -> cert.add(d.chave()));
        assertThat(cert).containsExactlyInAnyOrderElementsOf(TemplateCertificado.BRUTAS);
    }

    @Test
    void menuAgrupadoComFormatacoesCalculadasNoExemplo() {
        VariaveisContextoDTO m = registry.menu(ContextoVariaveis.EVENTO_INSCRICAO, null);
        assertThat(m.grupos()).extracting(VariaveisContextoDTO.Grupo::rotulo).containsExactly("Participante",
                "Evento", "Inscrição", "Pagamento", "Certificado", "Unidade", "Links", "Geral");
        VariavelDTO inicio = m.grupos().get(1).variaveis().stream().filter(v -> v.chave().equals("evento.dataInicio"))
                .findFirst().orElseThrow();
        assertThat(inicio.tipo()).isEqualTo(TipoVariavel.DATA);
        assertThat(inicio.formatacoes()).extracting(VariavelDTO.FormatacaoDTO::exemplo).contains("07/12/2026",
                "7 de dezembro de 2026", "segunda-feira, 7 de dezembro", "19:00");
        VariavelDTO qr = m.grupos().get(2).variaveis().stream().filter(v -> v.chave().equals("inscricao.qrcode"))
                .findFirst().orElseThrow();
        assertThat(qr.bruta()).isTrue();
        assertThat(qr.formatacoes()).isEmpty();
        assertThat(m.toleradas()).contains("link.descadastro");
        VariavelDTO hoje = m.grupos().get(7).variaveis().get(0);
        assertThat(hoje.chave()).isEqualTo("data.hoje");
        assertThat(hoje.formatacoes()).extracting(VariavelDTO.FormatacaoDTO::expressao).doesNotContain("horas");
    }

    @Test
    void mailingIncluiCamposExtrasDaUnidade() {
        when(contatos.chavesExtras(7L)).thenReturn(List.of("oab", "nome", "x-invalida"));
        Set<String> c = registry.conhecidas(ContextoVariaveis.MAILING_CONTATO, 7L);
        assertThat(c).contains("contato.oab", "contato.nome", "link.descadastro").doesNotContain("contato.x-invalida");
        assertThat(registry.problemas(ContextoVariaveis.MAILING_CONTATO, 7L, "{{contato.oab}}")).isEmpty();
        assertThat(registry.problemas(ContextoVariaveis.MAILING_CONTATO, 7L, "{{contato.apelido}}"))
                .containsExactly("Variável desconhecida: {{contato.apelido}}");
        // template global: os campos extras variam por unidade
        assertThat(registry.problemas(ContextoVariaveis.MAILING_CONTATO, null, "{{contato.apelido}}")).isEmpty();
        assertThat(registry.problemas(ContextoVariaveis.MAILING_CONTATO, null, "{{participante.nome}}")).isNotEmpty();
    }

    @Test
    void validacaoRecusaDesconhecidasFormatacoesESecoes() {
        assertThat(registry.problemas(ContextoVariaveis.EVENTO_INSCRICAO, null,
                "{{participante.nome}} {{evento.dataInicio | data:\"dd/MM\"}} {{#comissao.nome}}x{{/comissao.nome}}",
                "<a href=\"{{link.descadastro}}\">sair</a>")).isEmpty();
        List<String> p = registry.problemas(ContextoVariaveis.EVENTO_INSCRICAO, null,
                "{{participante.apelido}} {{evento.titulo | gritar}} {{evento.dataInicio | data:\"dd/bb\"}}"
                        + " {{evento.dataInicio | data}} {{#palestra.tema}}x{{/palestra.tema}}");
        assertThat(p).containsExactly("Variáveis desconhecidas: {{participante.apelido}}, {{#palestra.tema}}",
                "{{evento.titulo | gritar}}: formatação desconhecida \"gritar\"",
                "{{evento.dataInicio | data:\"dd/bb\"}}: formato de data inválido \"dd/bb\"",
                "{{evento.dataInicio | data}}: informe o formato da data, ex.: data:\"dd/MM/yyyy\"");
        assertThatThrownBy(() -> registry.validar(ContextoVariaveis.CERTIFICADO, null, "{{inscricao.codigo}}"))
                .isInstanceOf(NegocioException.class).hasMessageContaining("{{inscricao.codigo}}");
        registry.validar(ContextoVariaveis.CERTIFICADO, null, "{{certificado.dataEmissao | data:\"dd/MM/yyyy\"}}",
                null, "");
    }

    @Test
    void equipeNaoTemDadosDaInscricao() {
        assertThat(registry.problemas(ContextoVariaveis.EVENTO_EQUIPE, null, "{{inscricao.codigo}}")).isNotEmpty();
        assertThat(registry.problemas(ContextoVariaveis.EVENTO_GERAL, null, "{{participante.nome}}")).isNotEmpty();
        assertThat(registry.problemas(ContextoVariaveis.EVENTO_GERAL, null, "{{evento.titulo}} {{evento.link}}"))
                .isEmpty();
    }

    @Test
    void extensoSoValeParaDatasEApareceNoMenuDasDatas() {
        assertThat(registry.problemas(ContextoVariaveis.CERTIFICADO, null, "{{posse.data | extenso}}")).isEmpty();
        assertThat(registry.problemas(ContextoVariaveis.CERTIFICADO, null, "{{posse.comissao | extenso}}"))
                .singleElement().asString().contains("só vale para datas");
        assertThatThrownBy(() -> registry.validar(ContextoVariaveis.CERTIFICADO, null, "{{participante.nome | extenso}}"))
                .isInstanceOf(NegocioException.class);
        VariavelDTO data = registry.menu(ContextoVariaveis.CERTIFICADO, null).grupos().stream()
                .flatMap(g -> g.variaveis().stream()).filter(v -> v.chave().equals("posse.data")).findFirst()
                .orElseThrow();
        assertThat(data.formatacoes()).extracting(VariavelDTO.FormatacaoDTO::exemplo)
                .contains("Aos dez dias do mês de dezembro do ano de dois mil e vinte e seis");
    }

    @Test
    void variaveisDaPosseNoCertificado() {
        Set<String> chaves = new HashSet<>();
        CatalogoVariaveis.de(ContextoVariaveis.CERTIFICADO).forEach(d -> chaves.add(d.chave()));
        assertThat(chaves).contains("posse.data", "posse.comissao", "posse.cargo", "posse.mandato");
        assertThat(CatalogoVariaveis.exemplos(ContextoVariaveis.CERTIFICADO)).containsEntry("posse.mandato",
                "para o ano de 2026");
    }
}
