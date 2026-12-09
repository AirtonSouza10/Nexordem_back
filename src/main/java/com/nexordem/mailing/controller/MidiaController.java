package com.nexordem.mailing.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.dto.MidiaDTO;
import com.nexordem.mailing.service.MidiaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MAILING + "/midias")
@Tag(name = "Mailing - mídias")
@RequiredArgsConstructor
public class MidiaController {

    private final MidiaService service;

    @GetMapping
    public Page<MidiaDTO> listar(@RequestParam Long unidadeId, @RequestParam(required = false) String termo,
            @PageableDefault(size = 24, sort = "criadoEm", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listar(unidadeId, termo, pageable);
    }

    @Operation(summary = "Envia uma imagem (PNG, JPG ou WebP, até 10 MB); reduz para no máximo 1200px e comprime")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MidiaDTO enviar(@RequestParam Long unidadeId, @RequestPart("arquivo") MultipartFile arquivo) {
        return service.enviar(unidadeId, arquivo);
    }

    @Operation(summary = "Tira a imagem da biblioteca (e-mails já enviados continuam mostrando)")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }
}
