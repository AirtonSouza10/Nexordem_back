package com.nexordem.mailing.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.dto.SupressaoDTO;
import com.nexordem.mailing.dto.SupressaoRequestDTO;
import com.nexordem.mailing.service.SupressaoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MAILING + "/supressao")
@Tag(name = "Mailing - lista de supressão")
@RequiredArgsConstructor
public class SupressaoController {

    private final SupressaoService service;

    @GetMapping
    public Page<SupressaoDTO> listar(@RequestParam Long unidadeId, @RequestParam(required = false) String termo,
            @PageableDefault(size = 20, sort = "criadoEm", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listar(unidadeId, termo, pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupressaoDTO adicionar(@RequestBody @Valid SupressaoRequestDTO dto) {
        return service.adicionar(dto);
    }

    @Operation(summary = "Remove da supressão (somente SUPER_ADMIN e GESTOR)")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable Long id) {
        service.remover(id);
    }
}
