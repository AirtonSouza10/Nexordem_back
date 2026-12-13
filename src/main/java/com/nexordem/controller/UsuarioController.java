package com.nexordem.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import com.nexordem.dto.SistemaDisponivelDTO;
import com.nexordem.dto.StatusRequestDTO;
import com.nexordem.dto.UsuarioRequestDTO;
import com.nexordem.dto.UsuarioResponseDTO;
import com.nexordem.enumerator.Perfil;
import com.nexordem.service.UsuarioService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.USUARIOS)
@Tag(name = "Usuários da empresa")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioService usuarioService;

    @Operation(summary = "Lista usuários")
    @GetMapping
    public Page<UsuarioResponseDTO> listar(@RequestParam(required = false) String termo,
            @RequestParam(required = false) Perfil perfil,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Long unidadeId,
            @PageableDefault(size = 20, sort = "nome", direction = Sort.Direction.ASC) Pageable pageable) {
        return usuarioService.listar(termo, perfil, ativo, unidadeId, pageable);
    }

    @Operation(summary = "Sistemas liberados para a empresa e os perfis de cada um")
    @GetMapping("/sistemas-disponiveis")
    public List<SistemaDisponivelDTO> sistemasDisponiveis() {
        return usuarioService.sistemasDisponiveis();
    }

    @Operation(summary = "Detalhe do usuário")
    @GetMapping("/{id}")
    public UsuarioResponseDTO buscar(@PathVariable Long id) {
        return usuarioService.buscar(id);
    }

    @Operation(summary = "Cria usuário com unidades e acesso aos sistemas")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioResponseDTO criar(@RequestBody @Valid UsuarioRequestDTO dto) {
        return usuarioService.criar(dto);
    }

    @Operation(summary = "Atualiza usuário (senha opcional), unidades e acesso aos sistemas")
    @PutMapping("/{id}")
    public UsuarioResponseDTO atualizar(@PathVariable Long id, @RequestBody @Valid UsuarioRequestDTO dto) {
        return usuarioService.atualizar(id, dto);
    }

    @Operation(summary = "Ativa ou inativa o usuário")
    @PatchMapping("/{id}/status")
    public UsuarioResponseDTO alterarStatus(@PathVariable Long id, @RequestBody @Valid StatusRequestDTO dto) {
        return usuarioService.alterarStatus(id, dto.ativo());
    }
}
