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
import com.nexordem.dto.LogotiposEfetivosDTO;
import com.nexordem.dto.UnidadePublicaDTO;
import com.nexordem.dto.TipoPessoaDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.service.ArquivoService;
import com.nexordem.service.LogotipoService;
import com.nexordem.logotipo.LogotiposImpressao;
import com.nexordem.enumerator.VarianteLogotipo;
import com.nexordem.service.InscricaoService;
import com.nexordem.service.TipoPessoaService;
import com.nexordem.hub.EmpresaPublica;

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
    private final LogotipoService logotipoService;
    private final LogotiposImpressao logotiposImpressao;
    private final EmpresaPublica empresaPublica;

    @Operation(summary = "Tipos de inscrição disponíveis no formulário")
    @GetMapping("/tipos-pessoa")
    public List<TipoPessoaDTO> tipos(@RequestParam(required = false) String empresa) {
        return tipoPessoaService.publicos(empresaPublica.id(empresa));
    }

    @Operation(summary = "Unidades ativas, para o formulário de inscrição")
    @GetMapping("/unidades")
    public List<UnidadePublicaDTO> unidades(@RequestParam(required = false) String empresa) {
        return inscricaoService.unidadesAtivas(empresaPublica.id(empresa));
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
        // cada envio gera um id novo, entao o conteudo de uma URL nunca muda (cache longo e seguro)
        var resposta = ResponseEntity.ok().contentType(MediaType.parseMediaType(a.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .eTag("\"" + a.getHashSha256() + "\"")
                .header("X-Content-Type-Options", "nosniff");
        if ("image/svg+xml".equals(a.getContentType())) {
            // SVG aberto direto no navegador: nada de script nem recurso externo
            resposta.header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; img-src data:");
        }
        return resposta.body(arquivoService.conteudo(a));
    }

    @Operation(summary = "Logotipo do Nexordem em PNG (e-mails de quem ainda nao tem logotipo proprio)")
    @GetMapping(value = "/marca/nexordem.png", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> marcaNexordem() {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                .body(logotiposImpressao.nexordem(VarianteLogotipo.PRINCIPAL).png());
    }

    @Operation(summary = "Logotipos que valem para a unidade (sem unidadeId: os gerais do cliente)")
    @GetMapping("/logotipos")
    public LogotiposEfetivosDTO logotipos(@RequestParam(required = false) Long unidadeId,
            @RequestParam(required = false) String empresa) {
        return logotipoService.efetivos(unidadeId == null ? empresaPublica.id(empresa) : null, unidadeId);
    }

    @Operation(summary = "Envia uma inscrição (limite de envios por IP)")
    @PostMapping("/inscricoes")
    @ResponseStatus(HttpStatus.CREATED)
    public InscricaoRecebidaDTO inscrever(@RequestBody @Valid InscricaoPublicaDTO dto) {
        return inscricaoService.inscrever(dto);
    }
}
