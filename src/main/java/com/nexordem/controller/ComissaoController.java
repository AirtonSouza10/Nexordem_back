package com.nexordem.controller;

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

import com.nexordem.dto.ComissaoRequestDTO;
import com.nexordem.dto.ComissaoResponseDTO;
import com.nexordem.dto.StatusDiretoriaRequestDTO;
import com.nexordem.dto.StatusRequestDTO;
import com.nexordem.dto.VinculoRequestDTO;
import com.nexordem.dto.VinculoResponseDTO;
import com.nexordem.enumerator.StatusDiretoria;
import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.service.ComissaoService;
import com.nexordem.service.VinculoService;

@RestController
@RequestMapping(RequestMappingConstants.VERSAO)
@Tag(name = "Comissões")
@RequiredArgsConstructor
public class ComissaoController {

    private final ComissaoService comissaoService;
    private final VinculoService vinculoService;

    @Operation(summary = "Comissões da unidade, com contagens")
    @GetMapping("/unidades/{unidadeId}/comissoes")
    public Page<ComissaoResponseDTO> listar(@PathVariable Long unidadeId,
            @RequestParam(required = false) String nome,
            @RequestParam(required = false) StatusDiretoria statusDiretoria,
            @RequestParam(required = false) Boolean ativo,
            @PageableDefault(size = 50, sort = "nome", direction = Sort.Direction.ASC) Pageable pageable) {
        return comissaoService.listar(unidadeId, nome, statusDiretoria, ativo, pageable);
    }

    @Operation(summary = "Cria comissão na unidade")
    @PostMapping("/unidades/{unidadeId}/comissoes")
    @ResponseStatus(HttpStatus.CREATED)
    public ComissaoResponseDTO criar(@PathVariable Long unidadeId, @RequestBody @Valid ComissaoRequestDTO dto) {
        return comissaoService.criar(unidadeId, dto);
    }

    @Operation(summary = "Detalhe da comissão")
    @GetMapping("/comissoes/{id}")
    public ComissaoResponseDTO buscar(@PathVariable Long id) {
        return comissaoService.buscar(id);
    }

    @Operation(summary = "Atualiza comissão")
    @PutMapping("/comissoes/{id}")
    public ComissaoResponseDTO atualizar(@PathVariable Long id, @RequestBody @Valid ComissaoRequestDTO dto) {
        return comissaoService.atualizar(id, dto);
    }

    @Operation(summary = "Ativa ou inativa a comissão")
    @PatchMapping("/comissoes/{id}/status")
    public ComissaoResponseDTO alterarStatus(@PathVariable Long id, @RequestBody @Valid StatusRequestDTO dto) {
        return comissaoService.alterarStatus(id, dto.ativo());
    }

    @Operation(summary = "Fixa o status da diretoria (ex.: SEM_CONTATO) ou volta ao cálculo automático")
    @PatchMapping("/comissoes/{id}/status-diretoria")
    public ComissaoResponseDTO alterarStatusDiretoria(@PathVariable Long id, @RequestBody StatusDiretoriaRequestDTO dto) {
        return comissaoService.alterarStatusDiretoria(id, dto);
    }

    @Operation(summary = "Integrantes da comissão (sem status: pendentes e aprovados)")
    @GetMapping("/comissoes/{id}/vinculos")
    public Page<VinculoResponseDTO> vinculos(@PathVariable Long id,
            @RequestParam(required = false) StatusVinculo status,
            @RequestParam(required = false) VinculoService.Grupo grupo,
            @RequestParam(required = false) String termo,
            @PageableDefault(size = 100, sort = "pessoa.nomeCompleto", direction = Sort.Direction.ASC) Pageable pageable) {
        return vinculoService.listar(id, status, grupo, termo, pageable);
    }

    @Operation(summary = "Adiciona integrante (já aprovado)")
    @PostMapping("/comissoes/{id}/vinculos")
    @ResponseStatus(HttpStatus.CREATED)
    public VinculoResponseDTO adicionar(@PathVariable Long id, @RequestBody @Valid VinculoRequestDTO dto) {
        return vinculoService.adicionar(id, dto);
    }
}
