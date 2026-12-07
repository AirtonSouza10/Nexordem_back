package com.nexordem.controller;

import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.CertificadoParticipanteDTO;
import com.nexordem.dto.ConsultaInscricaoDTO;
import com.nexordem.dto.ValidacaoCertificadoDTO;
import com.nexordem.service.CertificadoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Validacao publica (QR code do certificado) e download pelo participante (codigo da inscricao + CPF). */
@RestController
@RequestMapping(RequestMappingConstants.PUBLICO)
@Tag(name = "Público: certificados")
@RequiredArgsConstructor
public class PublicoCertificadoController {

    private final CertificadoService service;

    @Operation(summary = "Confere um certificado pelo código de validação (sem CPF)")
    @GetMapping("/certificados/validar/{codigo}")
    public ValidacaoCertificadoDTO validar(@PathVariable String codigo) {
        return service.validar(codigo);
    }

    @Operation(summary = "Certificados válidos do participante no evento da inscrição")
    @PostMapping("/inscricoes-evento/certificados")
    public List<CertificadoParticipanteDTO> doParticipante(@RequestBody @Valid ConsultaInscricaoDTO dto) {
        return service.doParticipante(dto);
    }

    @PostMapping("/inscricoes-evento/certificados/{codigo}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable String codigo, @RequestBody @Valid ConsultaInscricaoDTO dto) {
        CertificadoService.Pdf p = service.pdfDoParticipante(dto, codigo);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(p.nome()).build().toString())
                .body(p.conteudo());
    }
}
