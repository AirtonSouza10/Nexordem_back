package com.nexordem.mailing.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.dto.CategoriaContatoDTO;
import com.nexordem.mailing.dto.CategoriaContatoRequestDTO;
import com.nexordem.mailing.service.CategoriaContatoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MAILING + "/categorias")
@Tag(name = "Mailing - categorias de contato")
@RequiredArgsConstructor
public class CategoriaContatoController {

    private final CategoriaContatoService service;

    @Operation(summary = "Categorias da unidade, com a contagem de contatos")
    @GetMapping
    public List<CategoriaContatoDTO> listar(@RequestParam Long unidadeId) {
        return service.listar(unidadeId);
    }

    @GetMapping("/{id}")
    public CategoriaContatoDTO buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoriaContatoDTO criar(@RequestBody @Valid CategoriaContatoRequestDTO dto) {
        return service.criar(dto);
    }

    @PutMapping("/{id}")
    public CategoriaContatoDTO atualizar(@PathVariable Long id, @RequestBody @Valid CategoriaContatoRequestDTO dto) {
        return service.atualizar(id, dto);
    }

    @Operation(summary = "Move todos os contatos para outra categoria")
    @PostMapping("/{id}/mover-contatos")
    public Map<String, Integer> mover(@PathVariable Long id, @RequestParam Long destinoId) {
        return Map.of("movidos", service.moverContatos(id, destinoId));
    }

    @Operation(summary = "Exclui a categoria; com contatos, exige moverPara")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @RequestParam(required = false) Long moverPara) {
        service.excluir(id, moverPara);
    }
}
