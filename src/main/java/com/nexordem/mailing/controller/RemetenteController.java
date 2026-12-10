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
import com.nexordem.mailing.dto.RemetenteDTO;
import com.nexordem.mailing.dto.RemetenteRequestDTO;
import com.nexordem.mailing.service.RemetenteService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MAILING + "/remetentes")
@Tag(name = "Mailing - remetentes")
@RequiredArgsConstructor
public class RemetenteController {

    private final RemetenteService service;

    @GetMapping
    public List<RemetenteDTO> listar(@RequestParam Long unidadeId) {
        return service.listar(unidadeId);
    }

    @Operation(summary = "Cadastra um remetente e manda o link de confirmação (só administrador)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RemetenteDTO criar(@RequestBody @Valid RemetenteRequestDTO dto) {
        return service.criar(dto);
    }

    @PutMapping("/{id}")
    public RemetenteDTO renomear(@PathVariable Long id, @RequestBody Map<String, String> corpo) {
        return service.atualizarNome(id, corpo.get("nome"));
    }

    @PostMapping("/{id}/reenviar")
    public RemetenteDTO reenviar(@PathVariable Long id) {
        return service.reenviarVerificacao(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }
}
