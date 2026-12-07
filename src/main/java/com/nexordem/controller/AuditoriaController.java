package com.nexordem.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.AuditoriaDTO;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.service.AuditoriaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.AUDITORIA)
@Tag(name = "Auditoria")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class AuditoriaController {

    private final AuditoriaService service;

    @Operation(summary = "Registros da auditoria, mais recentes primeiro")
    @GetMapping
    public Page<AuditoriaDTO> listar(@RequestParam(required = false) String entidade,
            @RequestParam(required = false) Long entidadeId, @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) AcaoAuditoria acao,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @PageableDefault(size = 20) Pageable pageable) {
        return service.listar(entidade, entidadeId, usuarioId, acao, de, ate, pageable);
    }

    @Operation(summary = "Nomes de entidades que já têm registros (para o filtro)")
    @GetMapping("/entidades")
    public List<String> entidades() {
        return service.entidades();
    }
}
