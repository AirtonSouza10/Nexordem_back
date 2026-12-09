package com.nexordem.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.PreferenciasUsuarioDTO;
import com.nexordem.service.PreferenciasUsuarioService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Dados do proprio usuario logado (qualquer perfil). */
@RestController
@RequestMapping(RequestMappingConstants.USUARIOS + "/me")
@Tag(name = "Meu usuário")
@RequiredArgsConstructor
public class MeuUsuarioController {

    private final PreferenciasUsuarioService preferenciasService;

    @Operation(summary = "Preferências de interface do usuário logado")
    @GetMapping("/preferencias")
    public PreferenciasUsuarioDTO preferencias() {
        return preferenciasService.minhas();
    }

    @Operation(summary = "Atualiza preferências de interface (campos omitidos mantêm o valor atual)")
    @PatchMapping("/preferencias")
    public PreferenciasUsuarioDTO atualizarPreferencias(@RequestBody @Valid PreferenciasUsuarioDTO dto) {
        return preferenciasService.atualizarMinhas(dto);
    }
}
