package com.nexordem.mailing.controller;

import java.util.List;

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
import com.nexordem.mailing.dto.AssinaturaDTO;
import com.nexordem.mailing.dto.AssinaturaRequestDTO;
import com.nexordem.mailing.dto.HtmlDTO;
import com.nexordem.mailing.dto.PreviaAssinaturaRequestDTO;
import com.nexordem.mailing.service.AssinaturaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MAILING + "/assinaturas")
@Tag(name = "Mailing - assinaturas")
@RequiredArgsConstructor
public class AssinaturaController {

    private final AssinaturaService service;

    @Operation(summary = "Assinaturas da unidade e as pessoais do usuário logado")
    @GetMapping
    public List<AssinaturaDTO> listar(@RequestParam Long unidadeId) {
        return service.listar(unidadeId);
    }

    @GetMapping("/{id}")
    public AssinaturaDTO buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @Operation(summary = "Cria uma assinatura pessoal ou, para gestores, da unidade")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AssinaturaDTO criar(@RequestBody @Valid AssinaturaRequestDTO dto) {
        return service.criar(dto);
    }

    @Operation(summary = "Altera a assinatura (e-mails já montados ou enviados não mudam)")
    @PutMapping("/{id}")
    public AssinaturaDTO atualizar(@PathVariable Long id, @RequestBody @Valid AssinaturaRequestDTO dto) {
        return service.atualizar(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }

    @Operation(summary = "HTML da assinatura sem salvar (pré-visualização)")
    @PostMapping("/previa")
    public HtmlDTO previa(@RequestBody @Valid PreviaAssinaturaRequestDTO dto) {
        return service.previa(dto);
    }
}
