package com.nexordem.controller;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.dto.AcessoEquipeRequestDTO;
import com.nexordem.dto.CancelamentoEventoDTO;
import com.nexordem.dto.EquipeEventoDTO;
import com.nexordem.dto.EquipeEventoRequestDTO;
import com.nexordem.dto.EventoRequestDTO;
import com.nexordem.dto.EventoResponseDTO;
import com.nexordem.dto.EventoResumoDTO;
import com.nexordem.dto.SessaoEventoDTO;
import com.nexordem.dto.SessaoEventoRequestDTO;
import com.nexordem.dto.UsuarioOpcaoDTO;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.TipoEvento;
import com.nexordem.service.EquipeEventoService;
import com.nexordem.service.EventoService;
import com.nexordem.service.QrCodeService;
import com.nexordem.service.SessaoEventoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.EVENTOS)
@Tag(name = "Eventos")
@RequiredArgsConstructor
public class EventoController {

    private final EventoService eventoService;
    private final SessaoEventoService sessaoService;
    private final EquipeEventoService equipeService;
    private final QrCodeService qrCodeService;

    @Value("${api.front.url:http://localhost:4200}")
    private String frontUrl;

    // ---------------------------- evento ----------------------------

    @Operation(summary = "Eventos visíveis ao usuário (escopo da unidade ou equipe do evento)")
    @GetMapping
    public Page<EventoResumoDTO> listar(@RequestParam(required = false) String termo,
            @RequestParam(required = false) Long unidadeId,
            @RequestParam(required = false) Long comissaoId,
            @RequestParam(required = false) StatusEvento status,
            @RequestParam(required = false) TipoEvento tipo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime ate,
            @PageableDefault(size = 30, sort = "dataInicio", direction = Sort.Direction.DESC) Pageable pageable) {
        return eventoService.listar(new EventoService.Filtro(termo, unidadeId, comissaoId, status, tipo, de, ate),
                pageable);
    }

    @Operation(summary = "Cria evento (rascunho)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EventoResponseDTO criar(@RequestBody @Valid EventoRequestDTO dto) {
        return eventoService.criar(dto);
    }

    @Operation(summary = "Detalhe do evento")
    @GetMapping("/{id}")
    public EventoResponseDTO buscar(@PathVariable Long id) {
        return eventoService.buscar(id);
    }

    @Operation(summary = "Atualiza os dados gerais do evento")
    @PutMapping("/{id}")
    public EventoResponseDTO atualizar(@PathVariable Long id, @RequestBody @Valid EventoRequestDTO dto) {
        return eventoService.atualizar(id, dto);
    }

    @Operation(summary = "Exclui um evento em rascunho")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        eventoService.excluir(id);
    }

    @Operation(summary = "Duplica o evento (dados, programação e equipe) como rascunho")
    @PostMapping("/{id}/duplicar")
    @ResponseStatus(HttpStatus.CREATED)
    public EventoResponseDTO duplicar(@PathVariable Long id) {
        return eventoService.duplicar(id);
    }

    @Operation(summary = "Publica o evento")
    @PostMapping("/{id}/publicar")
    public EventoResponseDTO publicar(@PathVariable Long id) {
        return eventoService.mudarStatus(id, EventoService.Acao.PUBLICAR);
    }

    @Operation(summary = "Volta o evento para rascunho")
    @PostMapping("/{id}/despublicar")
    public EventoResponseDTO despublicar(@PathVariable Long id) {
        return eventoService.mudarStatus(id, EventoService.Acao.DESPUBLICAR);
    }

    @Operation(summary = "Encerra as inscrições")
    @PostMapping("/{id}/encerrar-inscricoes")
    public EventoResponseDTO encerrarInscricoes(@PathVariable Long id) {
        return eventoService.mudarStatus(id, EventoService.Acao.ENCERRAR_INSCRICOES);
    }

    @Operation(summary = "Reabre as inscrições")
    @PostMapping("/{id}/reabrir-inscricoes")
    public EventoResponseDTO reabrirInscricoes(@PathVariable Long id) {
        return eventoService.mudarStatus(id, EventoService.Acao.REABRIR_INSCRICOES);
    }

    @Operation(summary = "Marca o evento como em andamento")
    @PostMapping("/{id}/iniciar")
    public EventoResponseDTO iniciar(@PathVariable Long id) {
        return eventoService.mudarStatus(id, EventoService.Acao.INICIAR);
    }

    @Operation(summary = "Finaliza o evento")
    @PostMapping("/{id}/finalizar")
    public EventoResponseDTO finalizar(@PathVariable Long id) {
        return eventoService.mudarStatus(id, EventoService.Acao.FINALIZAR);
    }

    @Operation(summary = "Cancela o evento")
    @PostMapping("/{id}/cancelar")
    public EventoResponseDTO cancelar(@PathVariable Long id, @RequestBody @Valid CancelamentoEventoDTO dto) {
        return eventoService.cancelar(id, dto.motivo());
    }

    @Operation(summary = "Envia o banner (PNG, JPG ou WebP, até 5 MB)")
    @PostMapping(path = "/{id}/banner", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EventoResponseDTO enviarBanner(@PathVariable Long id, @RequestParam("arquivo") MultipartFile arquivo) {
        return eventoService.enviarBanner(id, arquivo);
    }

    @Operation(summary = "Remove o banner")
    @DeleteMapping("/{id}/banner")
    public EventoResponseDTO removerBanner(@PathVariable Long id) {
        return eventoService.removerBanner(id);
    }

    @Operation(summary = "QR code (PNG) com o link público do evento")
    @GetMapping(path = "/{id}/qrcode", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qrcode(@PathVariable Long id) {
        EventoResponseDTO evento = eventoService.buscar(id);
        byte[] png = qrCodeService.png(frontUrl.replaceAll("/+$", "") + "/agenda/" + evento.slug(), 480);
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).contentType(MediaType.IMAGE_PNG).body(png);
    }

    // ---------------------------- programacao ----------------------------

    @Operation(summary = "Programação (sessões) do evento")
    @GetMapping("/{id}/sessoes")
    public List<SessaoEventoDTO> sessoes(@PathVariable Long id) {
        return sessaoService.listar(id);
    }

    @Operation(summary = "Adiciona sessão à programação")
    @PostMapping("/{id}/sessoes")
    @ResponseStatus(HttpStatus.CREATED)
    public SessaoEventoDTO criarSessao(@PathVariable Long id, @RequestBody @Valid SessaoEventoRequestDTO dto) {
        return sessaoService.criar(id, dto);
    }

    @Operation(summary = "Atualiza sessão")
    @PutMapping("/{id}/sessoes/{sessaoId}")
    public SessaoEventoDTO atualizarSessao(@PathVariable Long id, @PathVariable Long sessaoId,
            @RequestBody @Valid SessaoEventoRequestDTO dto) {
        return sessaoService.atualizar(id, sessaoId, dto);
    }

    @Operation(summary = "Remove sessão")
    @DeleteMapping("/{id}/sessoes/{sessaoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirSessao(@PathVariable Long id, @PathVariable Long sessaoId) {
        sessaoService.excluir(id, sessaoId);
    }

    // ---------------------------- equipe ----------------------------

    @Operation(summary = "Equipe do evento")
    @GetMapping("/{id}/equipe")
    public List<EquipeEventoDTO> equipe(@PathVariable Long id) {
        return equipeService.listar(id);
    }

    @Operation(summary = "Adiciona integrante à equipe (pessoa já cadastrada)")
    @PostMapping("/{id}/equipe")
    @ResponseStatus(HttpStatus.CREATED)
    public EquipeEventoDTO adicionarEquipe(@PathVariable Long id, @RequestBody @Valid EquipeEventoRequestDTO dto) {
        return equipeService.adicionar(id, dto);
    }

    @Operation(summary = "Atualiza integrante da equipe")
    @PutMapping("/{id}/equipe/{equipeId}")
    public EquipeEventoDTO atualizarEquipe(@PathVariable Long id, @PathVariable Long equipeId,
            @RequestBody @Valid EquipeEventoRequestDTO dto) {
        return equipeService.atualizar(id, equipeId, dto);
    }

    @Operation(summary = "Remove integrante da equipe")
    @DeleteMapping("/{id}/equipe/{equipeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removerEquipe(@PathVariable Long id, @PathVariable Long equipeId) {
        equipeService.remover(id, equipeId);
    }

    @Operation(summary = "Envia a foto do integrante (PNG, JPG ou WebP, até 5 MB)")
    @PostMapping(path = "/{id}/equipe/{equipeId}/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EquipeEventoDTO enviarFoto(@PathVariable Long id, @PathVariable Long equipeId,
            @RequestParam("arquivo") MultipartFile arquivo) {
        return equipeService.enviarFoto(id, equipeId, arquivo);
    }

    @Operation(summary = "Remove a foto do integrante")
    @DeleteMapping("/{id}/equipe/{equipeId}/foto")
    public EquipeEventoDTO removerFoto(@PathVariable Long id, @PathVariable Long equipeId) {
        return equipeService.removerFoto(id, equipeId);
    }

    @Operation(summary = "Dá (ou remove) acesso ao sistema para um organizador ou check-in")
    @PutMapping("/{id}/equipe/{equipeId}/acesso")
    public EquipeEventoDTO definirAcesso(@PathVariable Long id, @PathVariable Long equipeId,
            @RequestBody @Valid AcessoEquipeRequestDTO dto) {
        return equipeService.definirAcesso(id, equipeId, dto);
    }

    @Operation(summary = "Usuários que podem receber acesso ao evento (busca por nome ou e-mail)")
    @GetMapping("/{id}/usuarios-disponiveis")
    public List<UsuarioOpcaoDTO> usuariosDisponiveis(@PathVariable Long id, @RequestParam(required = false) String termo) {
        return equipeService.usuariosParaAcesso(id, termo);
    }
}
