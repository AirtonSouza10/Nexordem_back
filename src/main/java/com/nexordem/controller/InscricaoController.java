package com.nexordem.controller;

import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.nexordem.dto.LoteRequestDTO;
import com.nexordem.dto.ResultadoLoteDTO;
import com.nexordem.dto.VinculoResponseDTO;
import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.enumerator.TipoPessoa;
import com.nexordem.service.InscricaoService;
import com.nexordem.service.LoteService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.INSCRICOES)
@Tag(name = "Inscrições")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','GESTOR')")
@RequiredArgsConstructor
public class InscricaoController {

    private final InscricaoService inscricaoService;
    private final LoteService loteService;

    @Operation(summary = "Fila de inscrições (padrão: pendentes) das unidades do usuário")
    @GetMapping
    public Page<VinculoResponseDTO> listar(@RequestParam(required = false) StatusVinculo status,
            @RequestParam(required = false) Long unidadeId, @RequestParam(required = false) Long comissaoId,
            @RequestParam(required = false) TipoPessoa tipo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String termo,
            @PageableDefault(size = 20, sort = "dataInscricao", direction = Sort.Direction.ASC) Pageable pageable) {
        return inscricaoService.listar(status, unidadeId, comissaoId, tipo, de, ate, termo, pageable);
    }

    @Operation(summary = "Aprova várias inscrições; cada uma é processada separadamente")
    @PostMapping("/aprovar-lote")
    public ResultadoLoteDTO aprovarLote(@RequestBody @Valid LoteRequestDTO dto) {
        return loteService.aprovar(dto.ids());
    }

    @Operation(summary = "Rejeita várias inscrições, com motivo opcional")
    @PostMapping("/rejeitar-lote")
    public ResultadoLoteDTO rejeitarLote(@RequestBody @Valid LoteRequestDTO dto) {
        return loteService.rejeitar(dto.ids(), dto.motivo());
    }
}
