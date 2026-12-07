package com.nexordem.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.nexordem.dto.CategoriaParticipanteDTO;
import com.nexordem.dto.CategoriaParticipanteRequestDTO;
import com.nexordem.dto.StatusRequestDTO;
import com.nexordem.service.CategoriaParticipanteService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.CATEGORIAS_PARTICIPANTE)
@Tag(name = "Categorias de participante")
@RequiredArgsConstructor
public class CategoriaParticipanteController {

    private final CategoriaParticipanteService service;

    @Operation(summary = "Lista as categorias de participante dos eventos")
    @GetMapping
    public List<CategoriaParticipanteDTO> listar(@RequestParam(required = false) Boolean ativo) {
        return service.listar(ativo);
    }

    @Operation(summary = "Cadastra uma categoria")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public CategoriaParticipanteDTO criar(@RequestBody @Valid CategoriaParticipanteRequestDTO dto) {
        return service.criar(dto);
    }

    @Operation(summary = "Altera uma categoria (o código não muda)")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public CategoriaParticipanteDTO atualizar(@PathVariable Long id,
            @RequestBody @Valid CategoriaParticipanteRequestDTO dto) {
        return service.atualizar(id, dto);
    }

    @Operation(summary = "Ativa ou inativa uma categoria")
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public CategoriaParticipanteDTO alterarStatus(@PathVariable Long id, @RequestBody @Valid StatusRequestDTO dto) {
        return service.alterarStatus(id, dto.ativo());
    }
}
