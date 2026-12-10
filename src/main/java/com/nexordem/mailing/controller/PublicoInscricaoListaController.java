package com.nexordem.mailing.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.dto.FormularioPublicoDTO;
import com.nexordem.mailing.dto.InscricaoConfirmadaDTO;
import com.nexordem.mailing.dto.InscricaoListaRequestDTO;
import com.nexordem.mailing.service.InscricaoListaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Formulario publico de inscricao na lista (sem login, com captcha e confirmacao por e-mail). */
@RestController
@RequestMapping(RequestMappingConstants.PUBLICO + "/mailing/inscricao")
@Tag(name = "Público - mailing")
@RequiredArgsConstructor
public class PublicoInscricaoListaController {

    private final InscricaoListaService service;

    @Operation(summary = "Formulário de inscrição da unidade (404 quando desligado)")
    @GetMapping("/{unidadeId}")
    public FormularioPublicoDTO formulario(@PathVariable Long unidadeId) {
        return service.publico(unidadeId);
    }

    @Operation(summary = "Pedir a inscrição: envia o link de confirmação (resposta sempre igual)")
    @PostMapping("/{unidadeId}")
    public ResponseEntity<Void> inscrever(@PathVariable Long unidadeId, @RequestBody @Valid InscricaoListaRequestDTO dto,
            HttpServletRequest request) {
        service.inscrever(unidadeId, dto, request.getRemoteAddr());
        return ResponseEntity.accepted().build();
    }

    @Operation(summary = "Confirmar a inscrição pelo link do e-mail")
    @PostMapping("/confirmar/{token}")
    public InscricaoConfirmadaDTO confirmar(@PathVariable String token) {
        return service.confirmar(token);
    }
}
