package com.nexordem.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.ModeloEmailDTO;
import com.nexordem.dto.ModeloEmailRequestDTO;
import com.nexordem.dto.ModeloVisualDTO;
import com.nexordem.dto.PreviaEmailDTO;
import com.nexordem.dto.PreviaEmailRequestDTO;
import com.nexordem.dto.VariavelEmailDTO;
import com.nexordem.service.ModeloEmailService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MODELOS_EMAIL)
@Tag(name = "Modelos de e-mail")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','GESTOR')")
@RequiredArgsConstructor
public class ModeloEmailController {

    private final ModeloEmailService service;
    private final com.nexordem.service.MigracaoModelosEmailService migracao;

    @Operation(summary = "Simula a migração dos modelos antigos para os templates (relatório, sem gravar)")
    @GetMapping("/migracao")
    public com.nexordem.dto.RelatorioMigracaoEmailDTO simularMigracao() {
        return migracao.simular();
    }

    @Operation(summary = "Migra os modelos antigos para os templates (idempotente) e devolve o relatório")
    @PostMapping("/migracao")
    public com.nexordem.dto.RelatorioMigracaoEmailDTO migrar() {
        return migracao.executar();
    }

    @Operation(summary = "Modelos visíveis ao usuário (do sistema e das unidades dele)")
    @GetMapping
    public List<ModeloEmailDTO> listar() {
        return service.listar();
    }

    @Operation(summary = "Variáveis que podem ser usadas no assunto e no texto")
    @GetMapping("/variaveis")
    public List<VariavelEmailDTO> variaveis() {
        return service.variaveis();
    }

    @Operation(summary = "Pré-visualiza um modelo com uma inscrição real (código) ou com dados de exemplo")
    @PostMapping("/pre-visualizar")
    public PreviaEmailDTO previsualizar(@RequestBody @Valid PreviaEmailRequestDTO dto) {
        return service.previsualizar(dto);
    }

    @GetMapping("/{id}")
    public ModeloEmailDTO buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @Operation(summary = "Estado do editor visual do modelo")
    @GetMapping("/{id}/visual")
    public ModeloVisualDTO visual(@PathVariable Long id) {
        return service.visual(id);
    }

    @Operation(summary = "Salva o modelo feito no editor visual do mailing")
    @PutMapping("/{id}/visual")
    public ModeloEmailDTO salvarVisual(@PathVariable Long id, @RequestBody @Valid ModeloVisualDTO dto) {
        return service.salvarVisual(id, dto);
    }

    @Operation(summary = "Volta ao modelo simples (o texto de antes do editor visual)")
    @DeleteMapping("/{id}/visual")
    public ModeloEmailDTO desfazerVisual(@PathVariable Long id) {
        return service.desfazerVisual(id);
    }

    @Operation(summary = "Cria modelo (sem unidade = sistema todo, só SUPER_ADMIN)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ModeloEmailDTO criar(@RequestBody @Valid ModeloEmailRequestDTO dto) {
        return service.criar(dto);
    }

    @PutMapping("/{id}")
    public ModeloEmailDTO atualizar(@PathVariable Long id, @RequestBody @Valid ModeloEmailRequestDTO dto) {
        return service.atualizar(id, dto);
    }

    @Operation(summary = "Exclui modelo (os do sistema só podem ser desativados)")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }
}
