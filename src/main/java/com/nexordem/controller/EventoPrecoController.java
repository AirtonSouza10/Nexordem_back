package com.nexordem.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.nexordem.dto.ImportarRegrasDTO;
import com.nexordem.dto.LoteIngressoDTO;
import com.nexordem.dto.LoteIngressoRequestDTO;
import com.nexordem.dto.RegraDescontoDTO;
import com.nexordem.dto.RegraDescontoRequestDTO;
import com.nexordem.dto.ResultadoPrecoDTO;
import com.nexordem.dto.SimulacaoPrecoRequestDTO;
import com.nexordem.service.CalculadoraPrecoService;
import com.nexordem.service.EventoService;
import com.nexordem.service.LoteIngressoService;
import com.nexordem.service.RegraDescontoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Lotes, regras de desconto e simulacao de preco de um evento. */
@RestController
@RequestMapping(RequestMappingConstants.EVENTOS + "/{eventoId}")
@Tag(name = "Eventos: ingressos e descontos")
@RequiredArgsConstructor
public class EventoPrecoController {

    private final LoteIngressoService loteService;
    private final RegraDescontoService regraService;
    private final CalculadoraPrecoService calculadora;
    private final EventoService eventoService;

    // ---------------------------- lotes ----------------------------

    @Operation(summary = "Lotes de ingresso do evento")
    @GetMapping("/lotes")
    public List<LoteIngressoDTO> listarLotes(@PathVariable Long eventoId) {
        return loteService.listar(eventoId);
    }

    @Operation(summary = "Cria lote")
    @PostMapping("/lotes")
    @ResponseStatus(HttpStatus.CREATED)
    public LoteIngressoDTO criarLote(@PathVariable Long eventoId, @RequestBody @Valid LoteIngressoRequestDTO dto) {
        return loteService.criar(eventoId, dto);
    }

    @Operation(summary = "Altera lote")
    @PutMapping("/lotes/{id}")
    public LoteIngressoDTO atualizarLote(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestBody @Valid LoteIngressoRequestDTO dto) {
        return loteService.atualizar(eventoId, id, dto);
    }

    @Operation(summary = "Exclui lote sem inscrições")
    @DeleteMapping("/lotes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirLote(@PathVariable Long eventoId, @PathVariable Long id) {
        loteService.excluir(eventoId, id);
    }

    // ---------------------------- regras ----------------------------

    @Operation(summary = "Regras de desconto do evento")
    @GetMapping("/regras-desconto")
    public List<RegraDescontoDTO> listarRegras(@PathVariable Long eventoId) {
        return regraService.listarDoEvento(eventoId);
    }

    @Operation(summary = "Cria regra de desconto")
    @PostMapping("/regras-desconto")
    @ResponseStatus(HttpStatus.CREATED)
    public RegraDescontoDTO criarRegra(@PathVariable Long eventoId, @RequestBody @Valid RegraDescontoRequestDTO dto) {
        return regraService.criarNoEvento(eventoId, dto);
    }

    @Operation(summary = "Altera regra de desconto")
    @PutMapping("/regras-desconto/{id}")
    public RegraDescontoDTO atualizarRegra(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestBody @Valid RegraDescontoRequestDTO dto) {
        return regraService.atualizarNoEvento(eventoId, id, dto);
    }

    @Operation(summary = "Exclui regra ainda não usada (as usadas devem ser inativadas)")
    @DeleteMapping("/regras-desconto/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirRegra(@PathVariable Long eventoId, @PathVariable Long id) {
        regraService.excluirDoEvento(eventoId, id);
    }

    @Operation(summary = "Descontos padrão que podem ser importados (sistema todo e unidade do evento)")
    @GetMapping("/regras-desconto/modelos")
    public List<RegraDescontoDTO> modelos(@PathVariable Long eventoId) {
        return regraService.modelosParaEvento(eventoId);
    }

    @Operation(summary = "Copia descontos padrão para o evento")
    @PostMapping("/regras-desconto/importar")
    @ResponseStatus(HttpStatus.CREATED)
    public List<RegraDescontoDTO> importar(@PathVariable Long eventoId, @RequestBody @Valid ImportarRegrasDTO dto) {
        return regraService.importar(eventoId, dto.regraIds());
    }

    // ---------------------------- simulacao ----------------------------

    @Operation(summary = "Simula o preço para uma categoria, cupom, CPF ou comissão")
    @PostMapping("/simular-preco")
    public ResultadoPrecoDTO simular(@PathVariable Long eventoId, @RequestBody @Valid SimulacaoPrecoRequestDTO dto) {
        return calculadora.simular(eventoService.carregar(eventoId), dto);
    }
}
