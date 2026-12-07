package com.nexordem.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.UnidadeResponseDTO;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.service.UnidadeService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.UNIDADES)
@Tag(name = "Unidades")
@RequiredArgsConstructor
public class UnidadeController {

    private final UnidadeService unidadeService;

    @Operation(summary = "Lista unidades (gestor vê apenas as suas)")
    @GetMapping
    public Page<UnidadeResponseDTO> listar(@RequestParam(required = false) String nome,
            @RequestParam(required = false) TipoUnidade tipo,
            @RequestParam(required = false) Boolean ativo,
            @PageableDefault(size = 20, sort = "nome", direction = Sort.Direction.ASC) Pageable pageable) {
        return unidadeService.listar(nome, tipo, ativo, pageable);
    }

    @Operation(summary = "Detalhe da unidade")
    @GetMapping("/{id}")
    public UnidadeResponseDTO buscar(@PathVariable Long id) {
        return unidadeService.buscar(id);
    }
}
