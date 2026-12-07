package com.nexordem.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.DashboardDTO;
import com.nexordem.service.DashboardService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.DASHBOARD)
@Tag(name = "Dashboard")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','GESTOR')")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService service;

    @Operation(summary = "Resumo da unidade: totais e uma linha por comissão ativa")
    @GetMapping("/unidades/{id}")
    public DashboardDTO unidade(@PathVariable Long id) {
        return service.unidade(id);
    }
}
