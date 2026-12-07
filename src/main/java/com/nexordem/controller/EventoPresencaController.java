package com.nexordem.controller;

import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.dto.CheckinRequestDTO;
import com.nexordem.dto.PainelCheckinDTO;
import com.nexordem.dto.ParticipantePresencaDTO;
import com.nexordem.dto.PresencaLoteDTO;
import com.nexordem.dto.ResultadoCheckinDTO;
import com.nexordem.dto.ResultadoLoteDTO;
import com.nexordem.presenca.ListaPresencaPdf;
import com.nexordem.service.PresencaService;
import com.nexordem.service.PresencaService.FiltroPresenca;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Check-in e presenca. A equipe de check-in usa o painel, a busca e o check-in; a organizacao, o lote e o PDF. */
@RestController
@RequestMapping(RequestMappingConstants.EVENTOS + "/{eventoId}/presencas")
@Tag(name = "Eventos: presença")
@RequiredArgsConstructor
public class EventoPresencaController {

    private final PresencaService service;

    @Operation(summary = "Dados da tela de check-in: sessões, presentes por sessão e sessão sugerida")
    @GetMapping("/painel")
    public PainelCheckinDTO painel(@PathVariable Long eventoId) {
        return service.painel(eventoId);
    }

    @Operation(summary = "Inscritos com a presença na sessão e a frequência (CPF mascarado)",
            description = "Sem termo: só confirmados. Com termo (nome, CPF, e-mail ou código): inclui pendentes e lista de espera.")
    @GetMapping
    public Page<ParticipantePresencaDTO> listar(@PathVariable Long eventoId,
            @RequestParam(required = false) Long sessaoId, @RequestParam(required = false) String termo,
            @RequestParam(defaultValue = "TODOS") FiltroPresenca filtro, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size) {
        return service.listar(eventoId, sessaoId, termo, filtro, page, size);
    }

    @Operation(summary = "Registra o check-in pelo código (QR code) ou pela inscrição escolhida")
    @PostMapping("/checkin")
    public ResultadoCheckinDTO checkin(@PathVariable Long eventoId, @RequestBody @Valid CheckinRequestDTO dto) {
        return service.checkin(eventoId, dto);
    }

    @Operation(summary = "Desfaz uma presença")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desfazer(@PathVariable Long eventoId, @PathVariable Long id) {
        service.desfazer(eventoId, id);
    }

    @Operation(summary = "Marca ou desmarca presenças em lote (ex.: a partir da lista assinada)")
    @PostMapping("/lote")
    public ResultadoLoteDTO lote(@PathVariable Long eventoId, @RequestBody @Valid PresencaLoteDTO dto) {
        return service.lote(eventoId, dto);
    }

    @Operation(summary = "Lista de presença em PDF para assinatura")
    @GetMapping("/lista.pdf")
    public ResponseEntity<byte[]> listaPdf(@PathVariable Long eventoId,
            @RequestParam(required = false) Long sessaoId) {
        ListaPresencaPdf.Arquivo a = service.listaPdf(eventoId, sessaoId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(a.nome()).build().toString())
                .body(a.conteudo());
    }
}
