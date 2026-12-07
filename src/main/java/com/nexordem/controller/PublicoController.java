package com.nexordem.controller;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.nexordem.dto.ComissaoPublicaDTO;
import com.nexordem.dto.InscricaoPublicaDTO;
import com.nexordem.dto.InscricaoRecebidaDTO;
import com.nexordem.dto.UnidadePublicaDTO;
import com.nexordem.dto.TipoPessoaDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.service.ArquivoService;
import com.nexordem.service.InscricaoService;
import com.nexordem.service.TipoPessoaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.PUBLICO)
@Tag(name = "Público (sem login)")
@RequiredArgsConstructor
public class PublicoController {

    private final InscricaoService inscricaoService;
    private final TipoPessoaService tipoPessoaService;
    private final ArquivoService arquivoService;

    @Operation(summary = "Tipos de inscrição disponíveis no formulário")
    @GetMapping("/tipos-pessoa")
    public List<TipoPessoaDTO> tipos() {
        return tipoPessoaService.publicos();
    }

    @Operation(summary = "Unidades ativas, para o formulário de inscrição")
    @GetMapping("/unidades")
    public List<UnidadePublicaDTO> unidades() {
        return inscricaoService.unidadesAtivas();
    }

    @Operation(summary = "Comissões ativas de uma unidade")
    @GetMapping("/unidades/{id}/comissoes")
    public List<ComissaoPublicaDTO> comissoes(@PathVariable Long id) {
        return inscricaoService.comissoesAtivas(id);
    }

    @Operation(summary = "Arquivo público (banner de evento, foto de palestrante)")
    @GetMapping("/arquivos/{id}")
    public ResponseEntity<byte[]> arquivo(@PathVariable UUID id) {
        Arquivo a = arquivoService.buscarPublico(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(a.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                .header("X-Content-Type-Options", "nosniff")
                .body(arquivoService.conteudo(a));
    }

    @Operation(summary = "Envia uma inscrição (limite de envios por IP)")
    @PostMapping("/inscricoes")
    @ResponseStatus(HttpStatus.CREATED)
    public InscricaoRecebidaDTO inscrever(@RequestBody @Valid InscricaoPublicaDTO dto) {
        return inscricaoService.inscrever(dto);
    }
}
