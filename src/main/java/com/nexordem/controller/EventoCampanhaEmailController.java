package com.nexordem.controller;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.dto.AnexoCampanhaDTO;
import com.nexordem.dto.CampanhaEmailRequestDTO;
import com.nexordem.dto.DestinatariosCampanhaDTO;
import com.nexordem.dto.EmailMensagemDTO;
import com.nexordem.dto.EnvioEmailDTO;
import com.nexordem.dto.FiltroDestinatariosDTO;
import com.nexordem.dto.PreviaEmailDTO;
import com.nexordem.enumerator.StatusEmail;
import com.nexordem.service.CampanhaEmailService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Campanhas de e-mail do evento: destinatarios, previa, envio agora ou agendado e acompanhamento. */
@RestController
@RequestMapping(RequestMappingConstants.EVENTOS + "/{eventoId}/envios-email")
@Tag(name = "Eventos: campanhas de e-mail")
@RequiredArgsConstructor
public class EventoCampanhaEmailController {

    private final CampanhaEmailService service;

    @Operation(summary = "Modelos para começar a campanha no editor visual (divulgação e comunicado)")
    @GetMapping("/modelos")
    public java.util.List<com.nexordem.dto.ModeloEmailEventoDTO> modelos(@PathVariable Long eventoId) {
        return service.modelos(eventoId);
    }

    @Operation(summary = "Conteúdo de um modelo da galeria, para abrir no editor visual")
    @GetMapping("/modelos/{templateId}")
    public com.nexordem.dto.ConteudoModeloCampanhaDTO modelo(@PathVariable Long eventoId,
            @PathVariable Long templateId) {
        return service.conteudoModelo(eventoId, templateId);
    }

    @Operation(summary = "Quem recebe (e quem fica de fora) com o filtro")
    @PostMapping("/destinatarios")
    public DestinatariosCampanhaDTO destinatarios(@PathVariable Long eventoId,
            @RequestBody @Valid FiltroDestinatariosDTO filtro,
            @RequestParam(defaultValue = "false") boolean anexarCertificado) {
        return service.destinatarios(eventoId, filtro, anexarCertificado);
    }

    @Operation(summary = "O e-mail como sai para um destinatário real")
    @PostMapping("/pre-visualizar")
    public PreviaEmailDTO previsualizar(@PathVariable Long eventoId, @RequestBody @Valid CampanhaEmailRequestDTO dto) {
        return service.previsualizar(eventoId, dto);
    }

    @Operation(summary = "Envia um anexo extra (PDF até 10 MB ou imagem até 5 MB)")
    @PostMapping(value = "/anexos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AnexoCampanhaDTO anexo(@PathVariable Long eventoId, @RequestPart("arquivo") MultipartFile arquivo) {
        return service.receberAnexo(eventoId, arquivo);
    }

    @Operation(summary = "Cria a campanha: envia agora ou no horário agendado")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EnvioEmailDTO criar(@PathVariable Long eventoId, @RequestBody @Valid CampanhaEmailRequestDTO dto) {
        return service.criar(eventoId, dto);
    }

    @GetMapping
    public List<EnvioEmailDTO> listar(@PathVariable Long eventoId) {
        return service.listar(eventoId);
    }

    @GetMapping("/{id}")
    public EnvioEmailDTO detalhe(@PathVariable Long eventoId, @PathVariable Long id) {
        return service.detalhe(eventoId, id);
    }

    @Operation(summary = "Os e-mails da campanha, um por destinatário")
    @GetMapping("/{id}/mensagens")
    public Page<EmailMensagemDTO> mensagens(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestParam(required = false) StatusEmail status,
            @PageableDefault(size = 30, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return service.mensagens(eventoId, id, status, pageable);
    }

    @Operation(summary = "Cancela a agendada ou o que ainda não saiu")
    @PostMapping("/{id}/cancelar")
    public EnvioEmailDTO cancelar(@PathVariable Long eventoId, @PathVariable Long id) {
        return service.cancelar(eventoId, id);
    }

    @Operation(summary = "Coloca de novo na fila os e-mails da campanha que falharam")
    @PostMapping("/{id}/reenviar-falhas")
    public EnvioEmailDTO reenviarFalhas(@PathVariable Long eventoId, @PathVariable Long id) {
        return service.reenviarFalhas(eventoId, id);
    }
}
