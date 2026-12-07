package com.nexordem.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.service.ExportacaoService;
import com.nexordem.service.ExportacaoService.Arquivo;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.EXPORTACAO)
@Tag(name = "Exportação")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','GESTOR')")
@RequiredArgsConstructor
public class ExportacaoController {

    static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ExportacaoService service;

    @Operation(summary = "Comissões da unidade em .xlsx: resumo, integrantes e uma aba por comissão")
    @GetMapping("/unidades/{id}/comissoes")
    public ResponseEntity<byte[]> comissoes(@PathVariable Long id) {
        return resposta(service.comissoesDaUnidade(id));
    }

    @Operation(summary = "Pessoas em .xlsx (mesmos filtros da listagem; CPF mascarado)")
    @GetMapping("/pessoas")
    public ResponseEntity<byte[]> pessoas(@RequestParam(required = false) String termo,
            @RequestParam(required = false) String tipo, @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Long unidadeId) {
        return resposta(service.pessoas(termo, tipo, ativo, unidadeId));
    }

    @Operation(summary = "Inscrições em .xlsx (mesmos filtros da fila; por padrão, as pendentes)")
    @GetMapping("/inscricoes")
    public ResponseEntity<byte[]> inscricoes(@RequestParam(required = false) StatusVinculo status,
            @RequestParam(required = false) Long unidadeId, @RequestParam(required = false) Long comissaoId,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String termo) {
        return resposta(service.inscricoes(status, unidadeId, comissaoId, tipo, de, ate, termo));
    }

    private static ResponseEntity<byte[]> resposta(Arquivo arquivo) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(arquivo.nome()).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(arquivo.conteudo());
    }
}
