package com.nexordem.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.LoginRequestDTO;
import com.nexordem.dto.LoginResponseDTO;
import com.nexordem.dto.RefreshRequestDTO;
import com.nexordem.dto.UsuarioLogadoDTO;
import com.nexordem.service.AuthService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.AUTH)
@Tag(name = "Autenticação")
@RequiredArgsConstructor
public class AuthenticationController {

    private final AuthService authService;

    @Operation(summary = "Login (retorna access e refresh token)", security = {})
    @PostMapping("/login")
    public LoginResponseDTO login(@RequestBody @Valid LoginRequestDTO dto) {
        return authService.login(dto);
    }

    @Operation(summary = "Renova o access token a partir do refresh token", security = {})
    @PostMapping("/refresh")
    public LoginResponseDTO refresh(@RequestBody @Valid RefreshRequestDTO dto) {
        return authService.refresh(dto.refreshToken());
    }

    @Operation(summary = "Dados do usuário logado")
    @GetMapping("/me")
    public UsuarioLogadoDTO me() {
        return authService.usuarioLogado();
    }
}
