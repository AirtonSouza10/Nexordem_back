package com.nexordem.mailing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import com.nexordem.exceptions.NegocioException;
import com.nexordem.mailing.service.LeitorPlanilha;

class LeitorPlanilhaTest {

    @Test
    void csvComPontoEVirgulaAspasEBom() {
        String csv = "﻿Nome;E-mail;Obs\r\n\"Silva; Ana\";ana@x.com;\"linha 1\nlinha 2\"\r\n;;\r\nBruno;bruno@x.com;\"diz \"\"oi\"\"\"\n";
        List<List<String>> l = LeitorPlanilha.ler("contatos.csv", csv.getBytes(StandardCharsets.UTF_8), 100);
        assertThat(l).hasSize(3);
        assertThat(l.get(0)).containsExactly("Nome", "E-mail", "Obs");
        assertThat(l.get(1)).containsExactly("Silva; Ana", "ana@x.com", "linha 1\nlinha 2");
        assertThat(l.get(2)).containsExactly("Bruno", "bruno@x.com", "diz \"oi\"");
    }

    @Test
    void csvComVirgulaEmWindows1252() {
        byte[] bytes = "Nome,Email\nJoão,joao@x.com\n".getBytes(Charset.forName("windows-1252"));
        List<List<String>> l = LeitorPlanilha.ler("c.csv", bytes, 100);
        assertThat(l.get(1)).containsExactly("João", "joao@x.com");
    }

    @Test
    void xlsxPrimeiraAba() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            var s = wb.createSheet("Contatos");
            var h = s.createRow(0);
            h.createCell(0).setCellValue("Nome");
            h.createCell(1).setCellValue("E-mail");
            h.createCell(2).setCellValue("Telefone");
            var r = s.createRow(1);
            r.createCell(0).setCellValue("Carla");
            r.createCell(1).setCellValue("carla@x.com");
            r.createCell(2).setCellValue(61999990000d);
            wb.write(out);
            bytes = out.toByteArray();
        }
        List<List<String>> l = LeitorPlanilha.ler("c.xlsx", bytes, 100);
        assertThat(l.get(1)).containsExactly("Carla", "carla@x.com", "61999990000");
    }

    @Test
    void limiteDeLinhasEFormato() {
        StringBuilder sb = new StringBuilder("email\n");
        for (int i = 0; i < 5; i++) {
            sb.append("a").append(i).append("@x.com\n");
        }
        assertThatThrownBy(() -> LeitorPlanilha.ler("c.csv", sb.toString().getBytes(StandardCharsets.UTF_8), 3))
                .isInstanceOf(NegocioException.class).hasMessageContaining("3 linhas");
        assertThatThrownBy(() -> LeitorPlanilha.ler("c.pdf", new byte[] { 1, 2 }, 3))
                .isInstanceOf(NegocioException.class);
        assertThatThrownBy(() -> LeitorPlanilha.ler("c.csv", "email\n".getBytes(StandardCharsets.UTF_8), 3))
                .isInstanceOf(NegocioException.class).hasMessageContaining("cabeçalho");
    }
}
