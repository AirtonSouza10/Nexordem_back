package com.nexordem.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import com.nexordem.dto.PessoaRequestDTO;
import com.nexordem.dto.PessoaResponseDTO;
import com.nexordem.dto.PessoaResumoDTO;
import com.nexordem.dto.PessoaVinculoDTO;
import com.nexordem.dto.StatusRequestDTO;
import com.nexordem.enumerator.TipoPessoa;
import com.nexordem.service.PessoaService;

@RestController
@RequestMapping(RequestMappingConstants.PESSOAS)
@Tag(name = "Pessoas")
@RequiredArgsConstructor
public class PessoaController {

    private final PessoaService pessoaService;

    @Operation(summary = "Busca pessoas por nome, CPF ou OAB (CPF mascarado)")
    @GetMapping
    public Page<PessoaResumoDTO> listar(@RequestParam(required = false) String termo,
            @RequestParam(required = false) TipoPessoa tipo,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Long unidadeId,
            @PageableDefault(size = 20, sort = "nomeCompleto", direction = Sort.Direction.ASC) Pageable pageable) {
        return pessoaService.listar(termo, tipo, ativo, unidadeId, pageable);
    }

    @Operation(summary = "Localiza uma pessoa pelo CPF ou pela OAB em todo o cadastro (204 se não existir)")
    @GetMapping("/documento")
    public ResponseEntity<PessoaResumoDTO> buscarPorDocumento(@RequestParam(required = false) String cpf,
            @RequestParam(required = false) String oabNumero, @RequestParam(required = false) String oabUf) {
        return pessoaService.buscarPorDocumento(cpf, oabNumero, oabUf)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @Operation(summary = "Detalhe da pessoa (CPF completo)")
    @GetMapping("/{id}")
    public PessoaResponseDTO buscar(@PathVariable Long id) {
        return pessoaService.buscar(id);
    }

    @Operation(summary = "Comissões e cargos da pessoa")
    @GetMapping("/{id}/vinculos")
    public List<PessoaVinculoDTO> vinculos(@PathVariable Long id) {
        return pessoaService.vinculos(id);
    }

    @Operation(summary = "Cadastra pessoa")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PessoaResponseDTO criar(@RequestBody @Valid PessoaRequestDTO dto) {
        return pessoaService.criar(dto);
    }

    @Operation(summary = "Atualiza pessoa")
    @PutMapping("/{id}")
    public PessoaResponseDTO atualizar(@PathVariable Long id, @RequestBody @Valid PessoaRequestDTO dto) {
        return pessoaService.atualizar(id, dto);
    }

    @Operation(summary = "Ativa ou inativa o cadastro da pessoa")
    @PatchMapping("/{id}/status")
    public PessoaResponseDTO alterarStatus(@PathVariable Long id, @RequestBody @Valid StatusRequestDTO dto) {
        return pessoaService.alterarStatus(id, dto.ativo());
    }
}
