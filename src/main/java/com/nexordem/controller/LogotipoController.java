package com.nexordem.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.dto.LogotipoDTO;
import com.nexordem.dto.LogotiposEfetivosDTO;
import com.nexordem.enumerator.CorFundoLogotipo;
import com.nexordem.enumerator.VarianteLogotipo;
import com.nexordem.service.LogotipoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** Logotipos do cliente (Configuracoes > Identidade visual). */
@RestController
@RequestMapping(RequestMappingConstants.LOGOTIPOS)
@Tag(name = "Logotipos (identidade visual do cliente)")
@RequiredArgsConstructor
public class LogotipoController {

    private final LogotipoService service;

    @Operation(summary = "Logotipos ativos de uma unidade (sem unidadeId: os gerais do cliente)")
    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'GESTOR')")
    public List<LogotipoDTO> listar(@RequestParam(required = false) Long unidadeId) {
        return service.listar(unidadeId);
    }

    @Operation(summary = "Logotipos que valem para a unidade, já com o fallback (unidade > superior > cliente > Nexordem)")
    @GetMapping("/efetivos")
    public LogotiposEfetivosDTO efetivos(@RequestParam(required = false) Long unidadeId) {
        return service.efetivos(unidadeId);
    }

    @Operation(summary = "Envia um logotipo (SVG, PNG, JPG ou WEBP até 2 MB). SVG é sanitizado e ganha versão PNG.")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'GESTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public LogotipoDTO enviar(@RequestPart("arquivo") MultipartFile arquivo,
            @RequestParam VarianteLogotipo variante,
            @RequestParam(required = false) Long unidadeId,
            @RequestParam(required = false) String nome,
            @RequestParam(required = false) CorFundoLogotipo corFundoRecomendada,
            @RequestParam(required = false) Boolean padrao) {
        return service.enviar(arquivo, unidadeId, variante, nome, corFundoRecomendada, padrao);
    }

    @Operation(summary = "Define o logotipo como padrão da sua variante")
    @PatchMapping("/{id}/padrao")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'GESTOR')")
    public LogotipoDTO definirPadrao(@PathVariable Long id) {
        return service.definirPadrao(id);
    }

    @Operation(summary = "Remove o logotipo (o mais recente da mesma variante vira o padrão)")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'GESTOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable Long id) {
        service.remover(id);
    }
}
