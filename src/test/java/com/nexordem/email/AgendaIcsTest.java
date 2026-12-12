package com.nexordem.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.nexordem.entidade.Evento;
import com.nexordem.entidade.Unidade;

class AgendaIcsTest {

    @Test
    void eventoNoFormatoICalendarComHorarioEmUtcETextoEscapado() {
        Unidade u = new Unidade();
        u.setNome("Ceilândia");
        Evento e = new Evento();
        e.setId(7L);
        e.setUnidade(u);
        e.setTitulo("Seminário; Direito, Digital");
        e.setDataInicio(LocalDateTime.of(2026, 12, 7, 19, 0));
        e.setDataFim(LocalDateTime.of(2026, 12, 7, 22, 0));
        e.setLocal("Auditório");
        String ics = AgendaIcs.gerar(e, "https://exemplo/agenda/seminario");
        assertThat(ics).startsWith("BEGIN:VCALENDAR\r\n").contains("DTSTART:20261207T220000Z")
                .contains("DTEND:20261208T010000Z").contains("SUMMARY:Seminário\\; Direito\\, Digital")
                .contains("LOCATION:Auditório").endsWith("END:VCALENDAR\r\n");
        for (String linha : ics.split("\r\n")) {
            assertThat(linha.getBytes(java.nio.charset.StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75);
        }
    }
}
