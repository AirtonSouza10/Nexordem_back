package com.nexordem.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.AtivarEmailAutomaticoDTO;
import com.nexordem.dto.EmailAutomaticoDTO;
import com.nexordem.dto.EmailEventoTemplateDTO;
import com.nexordem.dto.EmailEventoTemplateRequestDTO;
import com.nexordem.dto.EmailsAutomaticosEventoDTO;
import com.nexordem.dto.EnvioTesteEventoDTO;
import com.nexordem.dto.PreviaEmailDTO;
import com.nexordem.dto.PreviaEmailEventoRequestDTO;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.service.EmailsAutomaticosEventoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Aba "E-mails automaticos" do evento: um item por finalidade, com o template em uso. */
@RestController
@RequestMapping(RequestMappingConstants.EVENTOS + "/{eventoId}/emails-automaticos/finalidades")
@Tag(name = "Eventos: e-mails automáticos")
@RequiredArgsConstructor
public class EventoEmailAutomaticoController {

    private final EmailsAutomaticosEventoService service;

    @Operation(summary = "E-mails do evento: ligado ou não e de onde vem o template (evento, unidade, sistema)")
    @GetMapping
    public EmailsAutomaticosEventoDTO listar(@PathVariable Long eventoId) {
        return service.listar(eventoId);
    }

    @PutMapping("/{finalidade}/ativo")
    public EmailAutomaticoDTO ativar(@PathVariable Long eventoId, @PathVariable FinalidadeEmailEvento finalidade,
            @RequestBody AtivarEmailAutomaticoDTO dto) {
        return service.ativar(eventoId, finalidade, dto.ativo());
    }

    @Operation(summary = "Dias antes do evento para o lembrete")
    @PutMapping("/LEMBRETE/dias/{dias}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void lembrete(@PathVariable Long eventoId, @PathVariable int dias) {
        service.lembrete(eventoId, dias);
    }

    @Operation(summary = "Template personalizado do evento (para o editor)")
    @GetMapping("/{finalidade}/template")
    public EmailEventoTemplateDTO template(@PathVariable Long eventoId,
            @PathVariable FinalidadeEmailEvento finalidade) {
        return service.template(eventoId, finalidade);
    }

    @Operation(summary = "Personalizar para este evento: copia o template em uso (devolve o existente, se houver)")
    @PostMapping("/{finalidade}/template")
    public EmailEventoTemplateDTO personalizar(@PathVariable Long eventoId,
            @PathVariable FinalidadeEmailEvento finalidade) {
        return service.personalizar(eventoId, finalidade);
    }

    @Operation(summary = "Modelos da finalidade (sistema e unidade) para servir de base")
    @GetMapping("/{finalidade}/modelos")
    public java.util.List<com.nexordem.dto.ModeloEmailEventoDTO> modelos(@PathVariable Long eventoId,
            @PathVariable FinalidadeEmailEvento finalidade) {
        return service.modelos(eventoId, finalidade);
    }

    @Operation(summary = "Personaliza a partir de um modelo da galeria (troca o conteúdo do personalizado)")
    @PostMapping("/{finalidade}/template/modelo/{modeloId}")
    public EmailEventoTemplateDTO usarModelo(@PathVariable Long eventoId,
            @PathVariable FinalidadeEmailEvento finalidade, @PathVariable Long modeloId) {
        return service.usarModelo(eventoId, finalidade, modeloId);
    }

    @PutMapping("/{finalidade}/template")
    public EmailEventoTemplateDTO salvar(@PathVariable Long eventoId, @PathVariable FinalidadeEmailEvento finalidade,
            @RequestBody @Valid EmailEventoTemplateRequestDTO dto) {
        return service.salvar(eventoId, finalidade, dto);
    }

    @Operation(summary = "Voltar ao padrão: arquiva o personalizado do evento")
    @DeleteMapping("/{finalidade}/template")
    public EmailAutomaticoDTO voltarAoPadrao(@PathVariable Long eventoId,
            @PathVariable FinalidadeEmailEvento finalidade) {
        return service.voltarAoPadrao(eventoId, finalidade);
    }

    @Operation(summary = "Prévia com uma inscrição do evento (ou participante de exemplo)")
    @PostMapping("/{finalidade}/previa")
    public PreviaEmailDTO previa(@PathVariable Long eventoId, @PathVariable FinalidadeEmailEvento finalidade,
            @RequestBody @Valid PreviaEmailEventoRequestDTO dto) {
        return service.previa(eventoId, finalidade, dto);
    }

    @Operation(summary = "Envio de teste (até 5 e-mails)")
    @PostMapping("/{finalidade}/teste")
    public EnvioTesteEventoDTO teste(@PathVariable Long eventoId, @PathVariable FinalidadeEmailEvento finalidade,
            @RequestBody @Valid PreviaEmailEventoRequestDTO dto) {
        return service.teste(eventoId, finalidade, dto);
    }
}
