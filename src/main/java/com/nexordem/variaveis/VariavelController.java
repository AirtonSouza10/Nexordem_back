package com.nexordem.variaveis;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.service.MailingAcessoService;
import com.nexordem.variaveis.dto.VariaveisContextoDTO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.VARIAVEIS)
@Tag(name = "Variáveis")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class VariavelController {

    private final VariavelRegistry registry;
    private final MailingAcessoService acesso;

    @Operation(summary = "Variáveis de um contexto, agrupadas para o menu dos editores, com exemplos e formatações")
    @GetMapping
    public VariaveisContextoDTO listar(@RequestParam ContextoVariaveis contexto,
            @RequestParam(required = false) Long unidadeId) {
        if (contexto == ContextoVariaveis.MAILING_CONTATO && unidadeId != null) {
            // os campos extras saem dos contatos da unidade
            acesso.exigir(unidadeId);
        }
        return registry.menu(contexto, unidadeId);
    }
}
