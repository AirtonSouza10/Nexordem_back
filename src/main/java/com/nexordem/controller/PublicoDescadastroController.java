package com.nexordem.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.DescadastroDTO;
import com.nexordem.service.DescadastroService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** Link "não quero mais receber comunicados" dos e-mails de campanha. */
@RestController
@RequestMapping(RequestMappingConstants.PUBLICO + "/descadastro")
@Tag(name = "Público: descadastro de comunicados")
@RequiredArgsConstructor
public class PublicoDescadastroController {

    private final DescadastroService service;

    @GetMapping("/{token}")
    public DescadastroDTO consultar(@PathVariable String token) {
        return service.consultar(token);
    }

    @Operation(summary = "Para de receber comunicados (e-mails da própria inscrição continuam)")
    @PostMapping("/{token}")
    public DescadastroDTO descadastrar(@PathVariable String token) {
        return service.descadastrar(token);
    }
}
