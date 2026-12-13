package com.nexordem.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.dto.ConsultaInscricaoDTO;
import com.nexordem.dto.EventoPublicoDTO;
import com.nexordem.dto.EventoPublicoResumoDTO;
import com.nexordem.dto.InscricaoPublicaEventoDTO;
import com.nexordem.dto.MinhaInscricaoDTO;
import com.nexordem.dto.ResultadoPrecoDTO;
import com.nexordem.dto.SimulacaoPublicaDTO;
import com.nexordem.service.CaptchaService;
import com.nexordem.service.InscricaoPublicaEventoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Eventos na area publica (sem login). Os POST tem limite por IP (LimitePublicoEventosFilter). */
@RestController
@RequestMapping(RequestMappingConstants.PUBLICO)
@Tag(name = "Público: eventos")
@RequiredArgsConstructor
public class PublicoEventoController {

    private final com.nexordem.hub.EmpresaPublica empresaPublica;
    private final InscricaoPublicaEventoService service;
    private final CaptchaService captcha;

    @org.springframework.beans.factory.annotation.Value("${api.front.url:http://localhost:4200}")
    private String frontUrl;

    @Operation(summary = "Configuração dos formulários públicos (chave do captcha, se ativo)")
    @GetMapping("/configuracao")
    public Map<String, Object> configuracao() {
        String chave = captcha.chaveSite();
        return chave == null ? Map.of() : Map.of("captchaChaveSite", chave);
    }

    @Operation(summary = "Agenda: eventos públicos com inscrições abertas ou em breve")
    @GetMapping("/eventos")
    public List<EventoPublicoResumoDTO> agenda(@RequestParam(required = false) Long unidadeId,
            @RequestParam(required = false) String empresa) {
        return service.agenda(empresaPublica.id(empresa), unidadeId);
    }

    @Operation(summary = "Página pública do evento")
    @GetMapping("/eventos/{slug}")
    public EventoPublicoDTO pagina(@PathVariable String slug) {
        return service.pagina(slug);
    }

    @Operation(summary = "Evento em formato de agenda (.ics)")
    @GetMapping(path = "/eventos/{slug}/agenda.ics", produces = "text/calendar;charset=UTF-8")
    public org.springframework.http.ResponseEntity<String> agenda(@PathVariable String slug) {
        String ics = service.agenda(slug, frontUrl + "/agenda/" + slug);
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + slug + ".ics\"")
                .contentType(MediaType.parseMediaType("text/calendar;charset=UTF-8")).body(ics);
    }

    @Operation(summary = "Calcula o preço antes de se inscrever")
    @PostMapping("/eventos/{slug}/simular-preco")
    public ResultadoPrecoDTO simular(@PathVariable String slug, @RequestBody @Valid SimulacaoPublicaDTO dto) {
        return service.simular(slug, dto);
    }

    @Operation(summary = "Inscrição pelo formulário público (dados em JSON + comprovante opcional)")
    @PostMapping(path = "/eventos/{slug}/inscricoes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MinhaInscricaoDTO inscrever(@PathVariable String slug, @RequestPart("dados") @Valid InscricaoPublicaEventoDTO dto,
            @RequestPart(name = "comprovante", required = false) MultipartFile comprovante,
            HttpServletRequest request) {
        return service.inscrever(slug, dto, comprovante, request.getRemoteAddr());
    }

    @Operation(summary = "Minha inscrição: consulta por código + CPF")
    @PostMapping("/inscricoes-evento/consulta")
    public MinhaInscricaoDTO consultar(@RequestBody @Valid ConsultaInscricaoDTO dto) {
        return service.consultar(dto);
    }

    @Operation(summary = "Minha inscrição: cancelar (até o prazo do evento)")
    @PostMapping("/inscricoes-evento/cancelar")
    public MinhaInscricaoDTO cancelar(@RequestBody @Valid ConsultaInscricaoDTO dto) {
        return service.cancelar(dto);
    }

    @Operation(summary = "Minha inscrição: enviar comprovante de categoria")
    @PostMapping(path = "/inscricoes-evento/comprovante", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MinhaInscricaoDTO comprovante(@RequestPart("dados") @Valid ConsultaInscricaoDTO dto,
            @RequestPart("arquivo") MultipartFile arquivo) {
        return service.enviarComprovanteCategoria(dto, arquivo);
    }

    @Operation(summary = "Minha inscrição: enviar comprovante de pagamento (PIX etc.)")
    @PostMapping(path = "/inscricoes-evento/pagamento", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MinhaInscricaoDTO pagamento(@RequestPart("dados") @Valid ConsultaInscricaoDTO dto,
            @RequestPart("arquivo") MultipartFile arquivo) {
        return service.enviarComprovantePagamento(dto, arquivo);
    }
}
