package com.nexordem.controller;

import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.ConfiguracaoEmailEventoDTO;
import com.nexordem.dto.EmailMensagemDTO;
import com.nexordem.enumerator.StatusEmail;
import com.nexordem.service.EmailEventoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** E-mails automaticos do evento e historico de envios. */
@RestController
@RequestMapping(RequestMappingConstants.EVENTOS + "/{eventoId}")
@Tag(name = "Eventos: e-mails")
@RequiredArgsConstructor
public class EventoEmailController {

    private final EmailEventoService service;

    @Operation(summary = "Quais e-mails automáticos o evento envia")
    @GetMapping("/emails-automaticos")
    public ConfiguracaoEmailEventoDTO configuracao(@PathVariable Long eventoId) {
        return service.configuracao(eventoId);
    }

    @PutMapping("/emails-automaticos")
    public ConfiguracaoEmailEventoDTO salvar(@PathVariable Long eventoId,
            @RequestBody @Valid ConfiguracaoEmailEventoDTO dto) {
        return service.salvar(eventoId, dto);
    }

    @Operation(summary = "E-mails do evento (fila e enviados)")
    @GetMapping("/emails")
    public Page<EmailMensagemDTO> listar(@PathVariable Long eventoId,
            @RequestParam(required = false) StatusEmail status,
            @PageableDefault(size = 30, sort = "criadoEm", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listar(eventoId, status, pageable);
    }

    @GetMapping("/emails/resumo")
    public Map<StatusEmail, Long> resumo(@PathVariable Long eventoId) {
        return service.resumo(eventoId);
    }

    @Operation(summary = "Texto do e-mail como foi gerado")
    @GetMapping("/emails/{id}/corpo")
    public Map<String, String> corpo(@PathVariable Long eventoId, @PathVariable Long id) {
        return Map.of("html", service.corpo(eventoId, id));
    }

    @Operation(summary = "Coloca de novo na fila um e-mail que falhou")
    @PostMapping("/emails/{id}/reenviar")
    public EmailMensagemDTO reenviar(@PathVariable Long eventoId, @PathVariable Long id) {
        return service.reenviar(eventoId, id);
    }

    @Operation(summary = "Coloca de novo na fila todos os e-mails do evento que falharam")
    @PostMapping("/emails/reenviar-falhas")
    public Map<String, Integer> reenviarFalhas(@PathVariable Long eventoId) {
        return Map.of("reenviados", service.reenviarFalhas(eventoId));
    }
}
