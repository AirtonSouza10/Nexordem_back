package com.nexordem.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.StatusRequestDTO;
import com.nexordem.dto.UnidadeRequestDTO;
import com.nexordem.dto.UnidadeResponseDTO;
import com.nexordem.enumerator.TipoUnidade;
import com.nexordem.service.UnidadeService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.UNIDADES)
@Tag(name = "Unidades")
@RequiredArgsConstructor
public class UnidadeController {

    private final UnidadeService unidadeService;

    @Operation(summary = "Lista unidades (gestor vê apenas as suas e as subseções da sua sede)")
    @GetMapping
    public Page<UnidadeResponseDTO> listar(@RequestParam(required = false) String nome,
            @RequestParam(required = false) TipoUnidade tipo,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Long unidadePaiId,
            @PageableDefault(size = 20, sort = "nome", direction = Sort.Direction.ASC) Pageable pageable) {
        return unidadeService.listar(nome, tipo, ativo, unidadePaiId, pageable);
    }

    @Operation(summary = "Detalhe da unidade")
    @GetMapping("/{id}")
    public UnidadeResponseDTO buscar(@PathVariable Long id) {
        return unidadeService.buscar(id);
    }

    @Operation(summary = "Cria unidade (SUPER_ADMIN; gestor da sede pode criar subseções)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UnidadeResponseDTO criar(@RequestBody @Valid UnidadeRequestDTO dto) {
        return unidadeService.criar(dto);
    }

    @Operation(summary = "Atualiza unidade (SUPER_ADMIN; gestor da sede pode editar subseções)")
    @PutMapping("/{id}")
    public UnidadeResponseDTO atualizar(@PathVariable Long id, @RequestBody @Valid UnidadeRequestDTO dto) {
        return unidadeService.atualizar(id, dto);
    }

    @Operation(summary = "Ativa ou inativa a unidade (soft delete)")
    @PatchMapping("/{id}/status")
    public UnidadeResponseDTO alterarStatus(@PathVariable Long id, @RequestBody @Valid StatusRequestDTO dto) {
        return unidadeService.alterarStatus(id, dto.ativo());
    }
}
