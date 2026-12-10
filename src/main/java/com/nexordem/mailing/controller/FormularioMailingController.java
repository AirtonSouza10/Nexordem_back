package com.nexordem.mailing.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.dto.FormularioMailingDTO;
import com.nexordem.mailing.service.InscricaoListaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Configuracao do formulario publico de inscricao na lista da unidade. */
@RestController
@RequestMapping(RequestMappingConstants.MAILING + "/formulario")
@Tag(name = "Mailing - formulário de inscrição")
@RequiredArgsConstructor
public class FormularioMailingController {

    private final InscricaoListaService service;

    @Operation(summary = "Configuração do formulário da unidade")
    @GetMapping
    public FormularioMailingDTO buscar(@RequestParam Long unidadeId) {
        return service.configuracao(unidadeId);
    }

    @Operation(summary = "Salvar a configuração do formulário (gestão)")
    @PutMapping
    public FormularioMailingDTO salvar(@RequestParam Long unidadeId, @RequestBody @Valid FormularioMailingDTO dto) {
        return service.salvar(unidadeId, dto);
    }
}
