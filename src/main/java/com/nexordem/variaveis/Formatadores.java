package com.nexordem.variaveis;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAccessor;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Formatacoes das variaveis: {{evento.dataInicio | data:"dd/MM/yyyy"}}, {{participante.nome | maiusculas}},
 * {{certificado.cargaHoraria | horas}} e o valor padrao {{contato.primeiroNome | "Prezado(a)"}}. Aplicadas da
 * esquerda para a direita.
 * <p>
 * As datas e cargas horarias chegam formatadas por extenso ("7 de dezembro de 2026", "3 horas"); o valor de
 * origem (data ISO, minutos) vem no mapa em chave + {@link #BRUTO} e e o que as formatacoes usam.
 */
public final class Formatadores {

    /** Sufixo da chave com o valor de origem: "evento.dataInicio@bruto" = "2026-12-07T19:00". */
    public static final String BRUTO = "@bruto";

    public static final Locale PT_BR = Locale.of("pt", "BR");

    public static final String DATA = "data";
    public static final String HORAS = "horas";
    public static final String MAIUSCULAS = "maiusculas";
    public static final String MINUSCULAS = "minusculas";
    public static final String CAPITALIZAR = "capitalizar";
    /** Data no estilo de ata: "Aos dez dias do mês de dezembro do ano de dois mil e vinte e seis". */
    public static final String EXTENSO_ATA = "extenso";

    /** Formatacoes conhecidas; so "data" recebe argumento (o padrao da data). */
    public static final Set<String> NOMES = Set.of(DATA, HORAS, MAIUSCULAS, MINUSCULAS, CAPITALIZAR, EXTENSO_ATA);

    /** Formatacoes que so fazem sentido em valores de data. */
    public static final Set<String> SO_DATA = Set.of(EXTENSO_ATA);

    private static final DateTimeFormatter EXTENSO = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", PT_BR);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", PT_BR);
    private static final Set<String> PARTICULAS = Set.of("de", "da", "do", "das", "dos", "e", "em", "na", "no");

    /**
     * Uma formatacao. nome nulo = valor padrao (argumento = o texto).
     */
    public record Filtro(String nome, String argumento) {

        public boolean padrao() {
            return nome == null;
        }
    }

    private Formatadores() {
    }

    /**
     * @param valor valor ja formatado (pode ser nulo)
     * @param bruto valor de origem (data ISO ou minutos), se houver
     */
    public static String aplicar(String valor, String bruto, List<Filtro> filtros) {
        String atual = valor == null ? "" : valor;
        String origem = bruto;
        for (Filtro f : filtros) {
            if (f.padrao()) {
                if (atual.isBlank()) {
                    atual = f.argumento() == null ? "" : f.argumento();
                    origem = null;
                }
                continue;
            }
            String antes = atual;
            atual = switch (f.nome()) {
                case DATA -> data(atual, origem, f.argumento());
                case HORAS -> horas(atual, origem);
                case MAIUSCULAS -> atual.toUpperCase(PT_BR);
                case MINUSCULAS -> atual.toLowerCase(PT_BR);
                case CAPITALIZAR -> capitalizar(atual);
                case EXTENSO_ATA -> ata(atual, origem);
                default -> atual;
            };
            if (!antes.equals(atual)) {
                origem = null;
            }
        }
        return atual;
    }

    /** Mensagem do problema na formatacao, ou nulo se estiver certa. */
    public static String problema(Filtro f) {
        if (f.padrao()) {
            return null;
        }
        if (!NOMES.contains(f.nome())) {
            return "formatação desconhecida \"" + f.nome() + "\"";
        }
        if (DATA.equals(f.nome())) {
            if (f.argumento() == null || f.argumento().isBlank()) {
                return "informe o formato da data, ex.: data:\"dd/MM/yyyy\"";
            }
            try {
                DateTimeFormatter.ofPattern(f.argumento(), PT_BR).format(LocalDateTime.of(2026, 12, 7, 19, 0));
            } catch (IllegalArgumentException | java.time.DateTimeException e) {
                return "formato de data inválido \"" + f.argumento() + "\"";
            }
        } else if (f.argumento() != null) {
            return "a formatação \"" + f.nome() + "\" não recebe valor";
        }
        return null;
    }

    private static String data(String valor, String bruto, String padrao) {
        if (padrao == null || padrao.isBlank()) {
            return valor;
        }
        TemporalAccessor t = lerData(bruto);
        if (t == null) {
            t = lerData(valor);
        }
        if (t == null) {
            return valor;
        }
        try {
            return DateTimeFormatter.ofPattern(padrao, PT_BR).format(t);
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            return valor;
        }
    }

    private static String ata(String valor, String bruto) {
        TemporalAccessor t = lerData(bruto);
        if (t == null) {
            t = lerData(valor);
        }
        if (t == null) {
            return valor;
        }
        return DataEmAta.formatar(LocalDate.from(t));
    }

    /** Minutos -> "3h" ou "1h30"; data e hora -> "19:00". */
    private static String horas(String valor, String bruto) {
        String fonte = bruto != null ? bruto : valor;
        if (fonte != null && fonte.trim().matches("\\d{1,7}")) {
            int minutos = Integer.parseInt(fonte.trim());
            int h = minutos / 60;
            int m = minutos % 60;
            return m == 0 ? h + "h" : (h == 0 ? m + "min" : h + "h" + (m < 10 ? "0" : "") + m);
        }
        TemporalAccessor t = lerData(fonte);
        if (t instanceof LocalDateTime d) {
            return d.format(HORA);
        }
        return valor;
    }

    private static TemporalAccessor lerData(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String x = s.trim();
        try {
            return LocalDateTime.parse(x);
        } catch (DateTimeParseException e) {
            // tenta os outros formatos
        }
        try {
            return OffsetDateTime.parse(x).toLocalDateTime();
        } catch (DateTimeParseException e) {
            // tenta os outros formatos
        }
        try {
            return LocalDate.parse(x);
        } catch (DateTimeParseException e) {
            // tenta os outros formatos
        }
        try {
            return LocalDate.parse(x.toLowerCase(PT_BR), EXTENSO);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String capitalizar(String s) {
        String[] partes = s.toLowerCase(PT_BR).split("(?<=\\s)|(?=\\s)");
        StringBuilder sb = new StringBuilder();
        boolean primeira = true;
        for (String p : partes) {
            if (p.isBlank()) {
                sb.append(p);
                continue;
            }
            if (!primeira && PARTICULAS.contains(p)) {
                sb.append(p);
            } else {
                sb.append(p.substring(0, 1).toUpperCase(PT_BR)).append(p.substring(1));
            }
            primeira = false;
        }
        return sb.toString();
    }
}
