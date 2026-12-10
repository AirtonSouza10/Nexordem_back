package com.nexordem.mailing.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import com.nexordem.exceptions.NegocioException;

/**
 * Le planilhas de contatos: .xlsx (primeira aba) ou .csv (separador ; , ou tab detectado no cabecalho; UTF-8 ou,
 * se nao for UTF-8 valido, Windows-1252, como o Excel brasileiro salva). Devolve o cabecalho na primeira linha.
 * Linhas totalmente vazias sao descartadas.
 */
public final class LeitorPlanilha {

    private LeitorPlanilha() {
    }

    public static List<List<String>> ler(String nomeArquivo, byte[] conteudo, int maxLinhas) {
        String nome = nomeArquivo == null ? "" : nomeArquivo.toLowerCase(Locale.ROOT);
        List<List<String>> linhas;
        if (nome.endsWith(".xlsx") || ehZip(conteudo)) {
            linhas = xlsx(conteudo, maxLinhas);
        } else if (nome.endsWith(".csv") || nome.endsWith(".txt") || nome.isEmpty()) {
            linhas = csv(texto(conteudo), maxLinhas);
        } else {
            throw new NegocioException("FORMATO_INVALIDO", "Envie um arquivo .csv ou .xlsx.");
        }
        if (linhas.isEmpty()) {
            throw new NegocioException("PLANILHA_VAZIA", "A planilha está vazia.");
        }
        if (linhas.size() < 2) {
            throw new NegocioException("PLANILHA_SEM_DADOS", "A planilha só tem o cabeçalho.");
        }
        return linhas;
    }

    private static boolean ehZip(byte[] b) {
        return b.length > 3 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4;
    }

    static String texto(byte[] b) {
        int inicio = b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF ? 3 : 0;
        ByteBuffer buf = ByteBuffer.wrap(b, inicio, b.length - inicio);
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(buf).toString();
        } catch (CharacterCodingException e) {
            return new String(b, inicio, b.length - inicio, Charset.forName("windows-1252"));
        }
    }

    /** CSV com aspas (RFC 4180): campos entre aspas podem ter separador, quebra de linha e "" escapado. */
    static List<List<String>> csv(String texto, int maxLinhas) {
        char sep = separador(texto);
        List<List<String>> linhas = new ArrayList<>();
        List<String> atual = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean aspas = false;
        for (int i = 0; i < texto.length(); i++) {
            char ch = texto.charAt(i);
            if (aspas) {
                if (ch == '"') {
                    if (i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
                        campo.append('"');
                        i++;
                    } else {
                        aspas = false;
                    }
                } else {
                    campo.append(ch);
                }
            } else if (ch == '"' && campo.isEmpty()) {
                aspas = true;
            } else if (ch == sep) {
                atual.add(campo.toString().trim());
                campo.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') {
                    i++;
                }
                atual.add(campo.toString().trim());
                campo.setLength(0);
                adicionar(linhas, atual, maxLinhas);
                atual = new ArrayList<>();
            } else {
                campo.append(ch);
            }
        }
        if (!campo.isEmpty() || !atual.isEmpty()) {
            atual.add(campo.toString().trim());
            adicionar(linhas, atual, maxLinhas);
        }
        return linhas;
    }

    private static void adicionar(List<List<String>> linhas, List<String> linha, int maxLinhas) {
        if (linha.stream().allMatch(String::isEmpty)) {
            return;
        }
        if (linhas.size() > maxLinhas) {
            throw new NegocioException("PLANILHA_GRANDE",
                    "A planilha passa de " + maxLinhas + " linhas. Divida o arquivo e importe em partes.");
        }
        linhas.add(linha);
    }

    private static char separador(String texto) {
        int fim = texto.indexOf('\n');
        String primeira = fim < 0 ? texto : texto.substring(0, fim);
        int pv = contar(primeira, ';');
        int vg = contar(primeira, ',');
        int tab = contar(primeira, '\t');
        if (tab > pv && tab > vg) {
            return '\t';
        }
        return pv >= vg && pv > 0 ? ';' : ',';
    }

    private static int contar(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == c) {
                n++;
            }
        }
        return n;
    }

    private static List<List<String>> xlsx(byte[] conteudo, int maxLinhas) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(conteudo))) {
            Sheet sheet = wb.getSheetAt(0);
            DataFormatter fmt = new DataFormatter(new Locale("pt", "BR"));
            List<List<String>> linhas = new ArrayList<>();
            int colunas = 0;
            for (Row row : sheet) {
                List<String> l = new ArrayList<>();
                int ultima = Math.max(row.getLastCellNum(), colunas);
                for (int c = 0; c < ultima; c++) {
                    Cell cell = row.getCell(c, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                    l.add(cell == null ? "" : fmt.formatCellValue(cell).trim());
                }
                if (linhas.isEmpty()) {
                    colunas = l.size();
                }
                adicionar(linhas, l, maxLinhas);
            }
            return linhas;
        } catch (IOException | RuntimeException e) {
            if (e instanceof NegocioException n) {
                throw n;
            }
            throw new NegocioException("PLANILHA_INVALIDA", "Não foi possível ler a planilha .xlsx.");
        }
    }
}
