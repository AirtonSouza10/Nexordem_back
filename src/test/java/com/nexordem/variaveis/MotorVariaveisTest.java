package com.nexordem.variaveis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.nexordem.certificado.TemplateCertificado;
import com.nexordem.email.TemplateEmail;

/** Engine unica: formatacoes, valor padrao, escape e compatibilidade com os modelos em Mustache. */
class MotorVariaveisTest {

    private static Map<String, String> valores() {
        Map<String, String> v = new LinkedHashMap<>();
        v.put("participante.nome", "maria da silva");
        v.put("evento.dataInicio", "7 de dezembro de 2026");
        v.put("evento.dataInicio" + Formatadores.BRUTO, "2026-12-07T19:00");
        v.put("evento.cargaHoraria", "1 hora e 30 minutos");
        v.put("evento.cargaHoraria" + Formatadores.BRUTO, "90");
        v.put("certificado.cargaHoraria", "12 horas");
        v.put("certificado.cargaHoraria" + Formatadores.BRUTO, "720");
        v.put("evento.titulo", "Direito & Tecnologia <2026>");
        v.put("comissao.nome", "");
        return v;
    }

    @Test
    void formataDatasComPadraoEmPortugues() {
        Map<String, String> v = valores();
        assertThat(MotorVariaveis.texto("{{evento.dataInicio | data:\"dd 'de' MMMM 'de' yyyy\"}}", v))
                .isEqualTo("07 de dezembro de 2026");
        assertThat(MotorVariaveis.texto("{{evento.dataInicio | data:\"dd/MM/yyyy\"}}", v)).isEqualTo("07/12/2026");
        assertThat(MotorVariaveis.texto("{{evento.dataInicio | data:\"EEEE\"}}", v)).isEqualTo("segunda-feira");
        // o editor grava as aspas como &quot;
        assertThat(MotorVariaveis.html("<p>{{evento.dataInicio | data:&quot;MMMM 'de' yyyy&quot;}}</p>", v, Map.of()))
                .isEqualTo("<p>dezembro de 2026</p>");
    }

    @Test
    void dataSemValorDeOrigemUsaOTextoPorExtenso() {
        Map<String, String> v = Map.of("certificado.dataEmissao", "10 de dezembro de 2026");
        assertThat(MotorVariaveis.texto("{{certificado.dataEmissao | data:\"dd/MM/yy\"}}", v)).isEqualTo("10/12/26");
        // texto que nao e data fica como esta
        assertThat(MotorVariaveis.texto("{{x | data:\"dd/MM\"}}", Map.of("x", "a definir"))).isEqualTo("a definir");
    }

    @Test
    void maiusculasMinusculasECapitalizar() {
        Map<String, String> v = valores();
        assertThat(MotorVariaveis.texto("{{participante.nome | maiusculas}}", v)).isEqualTo("MARIA DA SILVA");
        assertThat(MotorVariaveis.texto("{{participante.nome | capitalizar}}", v)).isEqualTo("Maria da Silva");
        assertThat(MotorVariaveis.texto("{{evento.dataInicio | data:\"MMMM\" | maiusculas}}", v)).isEqualTo("DEZEMBRO");
        assertThat(MotorVariaveis.texto("{{evento.titulo | minusculas}}", v)).isEqualTo("direito & tecnologia <2026>");
    }

    @Test
    void horasDeCargaHorariaEDeDataEHora() {
        Map<String, String> v = valores();
        assertThat(MotorVariaveis.texto("{{evento.cargaHoraria | horas}}", v)).isEqualTo("1h30");
        assertThat(MotorVariaveis.texto("{{certificado.cargaHoraria | horas}}", v)).isEqualTo("12h");
        assertThat(MotorVariaveis.texto("{{evento.dataInicio | horas}}", v)).isEqualTo("19:00");
    }

    @Test
    void valorPadraoSoQuandoVazioEEmCadeia() {
        Map<String, String> v = valores();
        assertThat(MotorVariaveis.texto("{{comissao.nome | \"sem comissão\"}}", v)).isEqualTo("sem comissão");
        assertThat(MotorVariaveis.texto("{{inexistente | \"a definir\" | maiusculas}}", v)).isEqualTo("A DEFINIR");
        assertThat(MotorVariaveis.texto("{{participante.nome | \"x\" | capitalizar}}", v)).isEqualTo("Maria da Silva");
    }

    @Test
    void valorFormatadoContinuaEscapadoNoHtml() {
        String r = MotorVariaveis.html("<h1>{{evento.titulo | maiusculas}}</h1>", valores(), Map.of());
        assertThat(r).isEqualTo("<h1>DIREITO &amp; TECNOLOGIA &lt;2026&gt;</h1>");
    }

    @Test
    void expressoesTrazemFiltrosEArgumentos() {
        var e = MotorVariaveis.expressoes("Oi {{contato.nome | capitalizar | \"colega\"}} {{evento.dataInicio | data:\"dd/MM\"}}");
        assertThat(e).hasSize(2);
        assertThat(e.get(0).filtros()).containsExactly(new Formatadores.Filtro("capitalizar", null),
                new Formatadores.Filtro(null, "colega"));
        assertThat(e.get(1).filtros()).containsExactly(new Formatadores.Filtro("data", "dd/MM"));
    }

    @Test
    void modelosEmMustacheGanhamFormatacoesESecoesContinuam() {
        TemplateEmail email = new TemplateEmail();
        String assunto = email.assunto("{{participante.nome | capitalizar}}, até {{evento.dataInicio | data:\"dd/MM\"}}"
                + "{{#comissao.nome}} pela {{comissao.nome}}{{/comissao.nome}}", valores());
        assertThat(assunto).isEqualTo("Maria da Silva, até 07/12");
        email.validar("{{participante.nome | maiusculas}} {{#evento.titulo}}x{{/evento.titulo}}");

        TemplateCertificado cert = new TemplateCertificado();
        assertThat(cert.puro("{{participante.nome | maiusculas}} — {{certificado.cargaHoraria | horas}}", valores()))
                .isEqualTo("MARIA DA SILVA — 12h");
        assertThat(cert.texto("{{evento.titulo | maiusculas}}", valores()))
                .isEqualTo("DIREITO &amp; TECNOLOGIA &lt;2026&gt;");
    }
}
