package com.nexordem.mailing.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.dto.DuplicarTemplateDTO;
import com.nexordem.mailing.dto.TemplateDTO;
import com.nexordem.mailing.dto.TemplateRequestDTO;
import com.nexordem.mailing.dto.TemplateResumoDTO;
import com.nexordem.mailing.dto.TemplateVersaoDTO;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.mailing.enumerator.CategoriaTemplate;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.service.TemplateService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MAILING + "/templates")
@Tag(name = "Mailing - templates")
@RequiredArgsConstructor
public class TemplateController {

    private final TemplateService service;

    @Operation(summary = "Galeria: templates globais (de fábrica primeiro) e os da unidade")
    @GetMapping
    public List<TemplateResumoDTO> listar(@RequestParam Long unidadeId,
            @RequestParam(required = false) CategoriaTemplate categoria,
            @RequestParam(defaultValue = "false") boolean arquivados,
            @RequestParam(required = false) EscopoTemplate escopo,
            @RequestParam(required = false) FinalidadeEmailEvento finalidade) {
        return service.listar(unidadeId, categoria, arquivados, escopo, finalidade);
    }

    @GetMapping("/{id}")
    public TemplateDTO buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @Operation(summary = "Cria um template (da unidade; sem unidade = global, só SUPER_ADMIN)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateDTO criar(@RequestBody @Valid TemplateRequestDTO dto) {
        return service.criar(dto);
    }

    @Operation(summary = "Altera o template; o conteúdo anterior vira uma versão")
    @PutMapping("/{id}")
    public TemplateDTO atualizar(@PathVariable Long id, @RequestBody @Valid TemplateRequestDTO dto) {
        return service.atualizar(id, dto);
    }

    @Operation(summary = "Duplica (inclusive os de fábrica) para a unidade")
    @PostMapping("/{id}/duplicar")
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateDTO duplicar(@PathVariable Long id, @RequestBody @Valid DuplicarTemplateDTO dto) {
        return service.duplicar(id, dto);
    }

    @PostMapping("/{id}/arquivar")
    public TemplateResumoDTO arquivar(@PathVariable Long id) {
        return service.arquivar(id, true);
    }

    @PostMapping("/{id}/desarquivar")
    public TemplateResumoDTO desarquivar(@PathVariable Long id) {
        return service.arquivar(id, false);
    }

    @Operation(summary = "Define (ou tira) o template de evento como padrão da finalidade na unidade ou no sistema")
    @PutMapping("/{id}/padrao")
    public TemplateResumoDTO padrao(@PathVariable Long id, @RequestParam(defaultValue = "true") boolean padrao) {
        return service.padrao(id, padrao);
    }

    @Operation(summary = "Exclui (os de fábrica não podem ser excluídos)")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }

    @Operation(summary = "Envia a miniatura gerada pelo editor (PNG ou JPG, até 2 MB)")
    @PostMapping(value = "/{id}/miniatura", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TemplateResumoDTO miniatura(@PathVariable Long id, @RequestPart("arquivo") MultipartFile arquivo) {
        return service.miniatura(id, arquivo);
    }

    @GetMapping("/{id}/versoes")
    public List<TemplateVersaoDTO> versoes(@PathVariable Long id) {
        return service.versoes(id);
    }

    @GetMapping("/{id}/versoes/{versao}")
    public TemplateVersaoDTO versao(@PathVariable Long id, @PathVariable int versao) {
        return service.versao(id, versao);
    }

    @Operation(summary = "Volta o conteúdo de uma versão anterior (o atual vira mais uma versão)")
    @PostMapping("/{id}/versoes/{versao}/restaurar")
    public TemplateDTO restaurar(@PathVariable Long id, @PathVariable int versao) {
        return service.restaurar(id, versao);
    }
}
