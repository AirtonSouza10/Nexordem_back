package com.nexordem.mailing.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.dto.PreviaEmailDTO;
import com.nexordem.dto.VariavelEmailDTO;
import com.nexordem.mailing.dto.EmailEditorRequestDTO;
import com.nexordem.mailing.dto.EnvioTesteDTO;
import com.nexordem.mailing.dto.EnvioTesteRequestDTO;
import com.nexordem.mailing.dto.MarcaUnidadeDTO;
import com.nexordem.mailing.dto.VerificacaoEmailDTO;
import com.nexordem.mailing.service.AssinaturaService;
import com.nexordem.mailing.service.EditorEmailService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MAILING + "/editor")
@Tag(name = "Mailing - editor de e-mail")
@RequiredArgsConstructor
public class EditorEmailController {

    private final EditorEmailService service;
    private final AssinaturaService assinaturas;

    @Operation(summary = "Variáveis disponíveis (padrão e campos extras dos contatos da unidade)")
    @GetMapping("/variaveis")
    public List<VariavelEmailDTO> variaveis(@RequestParam Long unidadeId) {
        return service.variaveis(unidadeId);
    }

    @Operation(summary = "E-mail como vai chegar, com os dados de um contato (ou de exemplo)")
    @PostMapping("/previa")
    public PreviaEmailDTO previa(@RequestBody @Valid EmailEditorRequestDTO dto) {
        return service.previa(dto);
    }

    @Operation(summary = "Checagens antes de enviar e versão texto")
    @PostMapping("/verificar")
    public VerificacaoEmailDTO verificar(@RequestBody @Valid EmailEditorRequestDTO dto) {
        return service.verificar(dto);
    }

    @Operation(summary = "Envia um teste para até 5 e-mails")
    @PostMapping("/teste")
    public EnvioTesteDTO teste(@RequestBody @Valid EnvioTesteRequestDTO dto) {
        return service.enviarTeste(dto);
    }

    @Operation(summary = "Logotipo efetivo da unidade (com o fallback) para o bloco \"Logo\"")
    @GetMapping("/marca")
    public MarcaUnidadeDTO marca(@RequestParam Long unidadeId) {
        return assinaturas.marca(unidadeId);
    }
}
