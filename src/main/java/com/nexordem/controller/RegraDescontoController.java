package com.nexordem.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.nexordem.dto.RegraDescontoDTO;
import com.nexordem.dto.RegraDescontoRequestDTO;
import com.nexordem.service.RegraDescontoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Descontos padrao (modelos): do sistema todo (SUPER_ADMIN) ou de uma unidade (gestores do escopo). */
@RestController
@RequestMapping(RequestMappingConstants.REGRAS_DESCONTO)
@Tag(name = "Descontos padrão")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','GESTOR')")
@RequiredArgsConstructor
public class RegraDescontoController {

    private final RegraDescontoService service;

    @Operation(summary = "Descontos padrão visíveis ao usuário")
    @GetMapping
    public List<RegraDescontoDTO> listar() {
        return service.listarModelos();
    }

    @Operation(summary = "Cria desconto padrão (sem unidade = sistema todo, só SUPER_ADMIN)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RegraDescontoDTO criar(@RequestBody @Valid RegraDescontoRequestDTO dto) {
        return service.criarModelo(dto);
    }

    @Operation(summary = "Altera desconto padrão")
    @PutMapping("/{id}")
    public RegraDescontoDTO atualizar(@PathVariable Long id, @RequestBody @Valid RegraDescontoRequestDTO dto) {
        return service.atualizarModelo(id, dto);
    }

    @Operation(summary = "Exclui desconto padrão")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluirModelo(id);
    }
}
