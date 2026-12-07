package com.nexordem.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.dto.FundoCertificadoDTO;
import com.nexordem.dto.ModeloCertificadoDTO;
import com.nexordem.dto.ModeloCertificadoRequestDTO;
import com.nexordem.dto.PreviaCertificadoRequestDTO;
import com.nexordem.dto.VariavelEmailDTO;
import com.nexordem.service.ModeloCertificadoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MODELOS_CERTIFICADO)
@Tag(name = "Modelos de certificado")
@RequiredArgsConstructor
public class ModeloCertificadoController {

    private final ModeloCertificadoService service;

    @Operation(summary = "Modelos visíveis (do sistema e das unidades do usuário)")
    @GetMapping
    public List<ModeloCertificadoDTO> listar() {
        return service.listar();
    }

    @Operation(summary = "Variáveis que os modelos e os textos podem usar")
    @GetMapping("/variaveis")
    public List<VariavelEmailDTO> variaveis() {
        return service.variaveis();
    }

    @Operation(summary = "PDF do modelo com dados de exemplo (sem salvar)")
    @PostMapping("/pre-visualizar")
    public ResponseEntity<byte[]> previsualizar(@RequestBody @Valid PreviaCertificadoRequestDTO dto) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).body(service.previsualizar(dto));
    }

    @Operation(summary = "Envia o fundo de um modelo (PNG, JPG ou PDF de uma página, até 10 MB)")
    @PostMapping(path = "/fundos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FundoCertificadoDTO fundo(@RequestPart("arquivo") MultipartFile arquivo) {
        return service.receberFundo(arquivo);
    }

    @Operation(summary = "Imagem do fundo para o editor (PDF vem como PNG da primeira página)")
    @GetMapping("/fundos/{id}")
    public ResponseEntity<byte[]> verFundo(@PathVariable UUID id) {
        ModeloCertificadoService.ImagemFundo f = service.imagemFundo(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(f.contentType())).body(f.conteudo());
    }

    @GetMapping("/{id}")
    public ModeloCertificadoDTO buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ModeloCertificadoDTO criar(@RequestBody @Valid ModeloCertificadoRequestDTO dto) {
        return service.criar(dto);
    }

    @PutMapping("/{id}")
    public ModeloCertificadoDTO atualizar(@PathVariable Long id, @RequestBody @Valid ModeloCertificadoRequestDTO dto) {
        return service.atualizar(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }
}
