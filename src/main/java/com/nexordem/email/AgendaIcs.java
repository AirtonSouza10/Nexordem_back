package com.nexordem.email;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import com.nexordem.entidade.Evento;
import com.nexordem.enumerator.ModalidadeEvento;

/** Arquivo .ics (iCalendar) de um evento, para o botao "Adicionar a agenda" dos e-mails. */
public final class AgendaIcs {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");

    private AgendaIcs() {
    }

    public static String gerar(Evento e, String linkPagina) {
        String local = e.getLocal() == null || e.getLocal().isBlank()
                ? (e.getModalidade() == ModalidadeEvento.ONLINE ? "Online" : "")
                : e.getLocal() + (e.getEndereco() == null || e.getEndereco().isBlank() ? "" : " - " + e.getEndereco());
        StringBuilder sb = new StringBuilder();
        linha(sb, "BEGIN:VCALENDAR");
        linha(sb, "VERSION:2.0");
        linha(sb, "PRODID:-//Nexordem//Eventos//PT-BR");
        linha(sb, "CALSCALE:GREGORIAN");
        linha(sb, "METHOD:PUBLISH");
        linha(sb, "BEGIN:VEVENT");
        linha(sb, "UID:evento-" + e.getId() + "@nexordem");
        linha(sb, "DTSTAMP:" + utc(LocalDateTime.now(FUSO)));
        linha(sb, "DTSTART:" + utc(e.getDataInicio()));
        linha(sb, "DTEND:" + utc(e.getDataFim()));
        linha(sb, "SUMMARY:" + escapar(e.getTitulo()));
        if (!local.isBlank()) {
            linha(sb, "LOCATION:" + escapar(local));
        }
        String transmissao = e.getLinkTransmissao() == null ? "" : e.getLinkTransmissao();
        linha(sb, "DESCRIPTION:" + escapar(("Organização: " + e.getUnidade().getNome()
                + (transmissao.isBlank() ? "" : "\nTransmissão: " + transmissao) + "\nMais informações: " + linkPagina)));
        linha(sb, "URL:" + escapar(linkPagina));
        linha(sb, "END:VEVENT");
        linha(sb, "END:VCALENDAR");
        return sb.toString();
    }

    private static String utc(LocalDateTime d) {
        return d.atZone(FUSO).withZoneSameInstant(ZoneOffset.UTC).format(UTC);
    }

    static String escapar(String s) {
        return s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r", "").replace("\n", "\\n");
    }

    /** Linhas de no maximo 75 octetos (RFC 5545), continuadas com espaco. */
    private static void linha(StringBuilder sb, String conteudo) {
        byte[] bytes = conteudo.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (bytes.length <= 75) {
            sb.append(conteudo).append("\r\n");
            return;
        }
        StringBuilder atual = new StringBuilder();
        int tamanho = 0;
        boolean primeira = true;
        for (int i = 0; i < conteudo.length();) {
            int cp = conteudo.codePointAt(i);
            String c = new String(Character.toChars(cp));
            int n = c.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            int limite = primeira ? 75 : 74;
            if (tamanho + n > limite) {
                sb.append(primeira ? "" : " ").append(atual).append("\r\n");
                atual.setLength(0);
                tamanho = 0;
                primeira = false;
            }
            atual.append(c);
            tamanho += n;
            i += Character.charCount(cp);
        }
        sb.append(primeira ? "" : " ").append(atual).append("\r\n");
    }
}
