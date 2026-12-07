package com.nexordem.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.nexordem.dto.StatusRequestDTO;
import com.nexordem.dto.TipoPessoaDTO;
import com.nexordem.dto.TipoPessoaRequestDTO;
import com.nexordem.service.TipoPessoaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.TIPOS_PESSOA)
@Tag(name = "Tipos de pessoa")
@RequiredArgsConstructor
public class TipoPessoaController {

    private final TipoPessoaService service;

    @Operation(summary = "Lista os tipos de pessoa")
    @GetMapping
    public List<TipoPessoaDTO> listar(@RequestParam(required = false) Boolean ativo) {
        return service.listar(ativo);
    }

    @Operation(summary = "Cadastra um novo tipo de pessoa")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public TipoPessoaDTO criar(@RequestBody @Valid TipoPessoaRequestDTO dto) {
        return service.criar(dto);
    }

    @Operation(summary = "Altera um tipo de pessoa")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public TipoPessoaDTO atualizar(@PathVariable Long id, @RequestBody @Valid TipoPessoaRequestDTO dto) {
        return service.atualizar(id, dto);
    }

    @Operation(summary = "Ativa ou inativa um tipo de pessoa")
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public TipoPessoaDTO alterarStatus(@PathVariable Long id, @RequestBody @Valid StatusRequestDTO dto) {
        return service.alterarStatus(id, dto.ativo());
    }
}
