package com.nexordem.controller;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.certificado.design.FontesCertificado;
import com.nexordem.dto.DesignCertificadoRequestDTO;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.service.DesignCertificadoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;

/** Editor visual de certificados: design de exemplo, previa e PDF no Chromium; fontes embutidas (publicas). */
@RestController
@Tag(name = "Editor visual de certificados")
@RequiredArgsConstructor
public class DesignCertificadoController {

    private final DesignCertificadoService service;

    @Operation(summary = "Design de exemplo (JSON v1)")
    @GetMapping(RequestMappingConstants.MODELOS_CERTIFICADO + "/design/exemplos/{nome}")
    public JsonNode exemplo(@PathVariable String nome) {
        return service.exemplo(nome);
    }

    @Operation(summary = "Design com as variáveis trocadas por dados de exemplo (o editor desenha este resultado)")
    @PostMapping(RequestMappingConstants.MODELOS_CERTIFICADO + "/design/previa")
    public JsonNode previa(@RequestBody @Valid DesignCertificadoRequestDTO dto) {
        return service.previa(dto.design(), dto.valores());
    }

    @Operation(summary = "PDF do design com dados de exemplo (Chromium)")
    @PostMapping(RequestMappingConstants.MODELOS_CERTIFICADO + "/design/pdf")
    public ResponseEntity<byte[]> pdf(@RequestBody @Valid DesignCertificadoRequestDTO dto) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).body(service.pdf(dto.design(), dto.valores()));
    }

    @Operation(summary = "Fonte embutida do editor de certificados (SIL OFL)")
    @GetMapping(RequestMappingConstants.PUBLICO + "/certificados/fontes/{arquivo}")
    public ResponseEntity<byte[]> fonte(@PathVariable String arquivo) {
        byte[] conteudo = FontesCertificado.conteudo(arquivo);
        if (conteudo == null) {
            throw new RecursoNaoEncontradoException("Fonte", arquivo);
        }
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("font/woff2"))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic()).body(conteudo);
    }
}
