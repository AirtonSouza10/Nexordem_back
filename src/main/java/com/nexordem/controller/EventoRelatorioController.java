package com.nexordem.controller;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.RelatorioEventoDTO;
import com.nexordem.service.ExportacaoService;
import com.nexordem.service.RelatorioEventoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.EVENTOS + "/{eventoId}/relatorios")
@Tag(name = "Eventos: painel e relatórios")
@RequiredArgsConstructor
public class EventoRelatorioController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final RelatorioEventoService relatorios;

    @Operation(summary = "Indicadores do evento: inscrições por situação e categoria, arrecadação prevista x "
            + "confirmada, descontos concedidos, presença por sessão e certificados")
    @GetMapping
    public RelatorioEventoDTO relatorio(@PathVariable Long eventoId) {
        return relatorios.relatorio(eventoId);
    }

    @Operation(summary = "Exporta os relatórios do evento (.xlsx, uma aba por relatório)")
    @GetMapping("/exportar")
    public ResponseEntity<byte[]> exportar(@PathVariable Long eventoId) {
        ExportacaoService.Arquivo a = relatorios.exportar(eventoId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(a.nome()).build().toString())
                .body(a.conteudo());
    }
}
