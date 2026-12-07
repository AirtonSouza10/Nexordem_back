package com.nexordem.utils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Monta arquivos .xlsx simples: cada aba tem um cabecalho em negrito, filtro e primeira linha congelada.
 * Textos sao gravados como texto (nunca como formula), entao conteudo digitado por terceiros nao e executado.
 */
public final class PlanilhaXlsx implements AutoCloseable {

    private static final int LARGURA_MAXIMA = 60;

    private final XSSFWorkbook workbook = new XSSFWorkbook();
    private final CellStyle cabecalho;
    private final CellStyle negrito;
    private final CellStyle data;
    private final CellStyle dataHora;
    private final Set<String> nomesUsados = new HashSet<>();

    public PlanilhaXlsx() {
        Font fonteNegrito = workbook.createFont();
        fonteNegrito.setBold(true);

        cabecalho = workbook.createCellStyle();
        cabecalho.setFont(fonteNegrito);
        cabecalho.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        cabecalho.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        cabecalho.setBorderBottom(BorderStyle.THIN);

        negrito = workbook.createCellStyle();
        negrito.setFont(fonteNegrito);

        short formatoData = workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy");
        data = workbook.createCellStyle();
        data.setDataFormat(formatoData);
        short formatoDataHora = workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy hh:mm");
        dataHora = workbook.createCellStyle();
        dataHora.setDataFormat(formatoDataHora);
    }

    /**
     * Cria uma aba com cabecalho e linhas. Se {@code rodape} nao for nulo, vira uma ultima linha em negrito.
     */
    public void aba(String nome, List<String> colunas, List<List<Object>> linhas, List<Object> rodape) {
        Sheet sheet = workbook.createSheet(nomeUnico(nome));
        int[] larguras = new int[colunas.size()];

        Row header = sheet.createRow(0);
        for (int i = 0; i < colunas.size(); i++) {
            Cell c = header.createCell(i);
            c.setCellValue(colunas.get(i));
            c.setCellStyle(cabecalho);
            larguras[i] = colunas.get(i).length();
        }
        int r = 1;
        for (List<Object> linha : linhas) {
            escrever(sheet.createRow(r++), linha, larguras, null);
        }
        if (rodape != null) {
            escrever(sheet.createRow(r++), rodape, larguras, negrito);
        }
        sheet.createFreezePane(0, 1);
        if (!linhas.isEmpty()) {
            sheet.setAutoFilter(new CellRangeAddress(0, linhas.size(), 0, colunas.size() - 1));
        }
        for (int i = 0; i < larguras.length; i++) {
            sheet.setColumnWidth(i, (Math.min(larguras[i], LARGURA_MAXIMA) + 3) * 256);
        }
    }

    private void escrever(Row row, List<Object> valores, int[] larguras, CellStyle estilo) {
        for (int i = 0; i < valores.size(); i++) {
            Object v = valores.get(i);
            if (v == null) {
                continue;
            }
            Cell c = row.createCell(i);
            int tamanho;
            switch (v) {
                case Number n -> {
                    c.setCellValue(n.doubleValue());
                    tamanho = String.valueOf(n).length();
                }
                case LocalDateTime d -> {
                    c.setCellValue(d);
                    c.setCellStyle(dataHora);
                    tamanho = 16;
                }
                case LocalDate d -> {
                    c.setCellValue(d);
                    c.setCellStyle(data);
                    tamanho = 10;
                }
                case Boolean b -> {
                    c.setCellValue(b ? "Sim" : "Não");
                    tamanho = 3;
                }
                default -> {
                    String s = v.toString();
                    c.setCellValue(s);
                    tamanho = s.length();
                }
            }
            if (estilo != null) {
                c.setCellStyle(estilo);
            }
            if (i < larguras.length) {
                larguras[i] = Math.max(larguras[i], tamanho);
            }
        }
    }

    /** Nome de aba valido (max. 31 caracteres, sem : \ / ? * [ ]) e sem repetir. */
    private String nomeUnico(String nome) {
        String base = WorkbookUtil.createSafeSheetName(nome == null || nome.isBlank() ? "Aba" : nome.strip())
                .replaceAll("\\s+", " ").strip();
        String candidato = base;
        int n = 2;
        while (!nomesUsados.add(candidato.toLowerCase())) {
            String sufixo = " (" + n++ + ")";
            candidato = base.substring(0, Math.min(base.length(), 31 - sufixo.length())) + sufixo;
        }
        return candidato;
    }

    public byte[] bytes() {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void close() {
        try {
            workbook.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
