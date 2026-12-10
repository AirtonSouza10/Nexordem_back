package com.nexordem.mailing.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.dto.DescadastrarRequestDTO;
import com.nexordem.mailing.dto.DescadastroMailingDTO;
import com.nexordem.mailing.dto.PreferenciasRequestDTO;
import com.nexordem.mailing.dto.RemetenteDTO;
import com.nexordem.mailing.dto.VersaoWebDTO;
import com.nexordem.mailing.service.PublicoMailingService;
import com.nexordem.mailing.service.RastreamentoMailingService;
import com.nexordem.mailing.service.RemetenteService;
import com.nexordem.mailing.service.RetornosMailingService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Links dos e-mails de campanha (sem login): descadastro, preferencias, versao web e retornos do provedor. */
@RestController
@RequestMapping(RequestMappingConstants.PUBLICO + "/mailing")
@Tag(name = "Público - mailing")
@RequiredArgsConstructor
public class PublicoCampanhaController {

    private final PublicoMailingService service;
    private final RemetenteService remetentes;
    private final RetornosMailingService retornos;
    private final RastreamentoMailingService rastreamento;

    @Value("${api.mailing.retornos.segredo:}")
    private String segredoRetornos;

    @Operation(summary = "Situação do destinatário do link")
    @GetMapping("/descadastro/{token}")
    public DescadastroMailingDTO consultar(@PathVariable String token) {
        return service.consultar(token);
    }

    @Operation(summary = "Não receber mais e-mails da unidade (motivo opcional)")
    @PostMapping("/descadastro/{token}")
    public DescadastroMailingDTO descadastrar(@PathVariable String token,
            @RequestBody(required = false) @Valid DescadastrarRequestDTO dto) {
        return service.descadastrar(token, dto == null ? null : dto.motivo());
    }

    @Operation(summary = "Descadastro em um clique (List-Unsubscribe-Post, RFC 8058)")
    @PostMapping("/descadastro/{token}/um-clique")
    public ResponseEntity<Void> umClique(@PathVariable String token) {
        service.descadastrar(token, "Descadastro em um clique pelo provedor de e-mail");
        return ResponseEntity.ok().build();
    }

    @GetMapping("/preferencias/{token}")
    public DescadastroMailingDTO preferencias(@PathVariable String token) {
        return service.consultar(token);
    }

    @Operation(summary = "Troca a área de interesse (categoria), se a unidade permitir")
    @PostMapping("/preferencias/{token}")
    public DescadastroMailingDTO salvarPreferencias(@PathVariable String token,
            @RequestBody @Valid PreferenciasRequestDTO dto) {
        return service.trocarCategoria(token, dto.categoriaId());
    }

    @Operation(summary = "O e-mail como o destinatário recebeu (\"ver no navegador\")")
    @GetMapping("/ver/{token}")
    public VersaoWebDTO ver(@PathVariable String token) {
        return service.versaoWeb(token);
    }

    @Operation(summary = "Confirma um remetente pelo link enviado a ele")
    @PostMapping("/remetentes/confirmar/{token}")
    public RemetenteDTO confirmarRemetente(@PathVariable String token) {
        return remetentes.confirmar(token);
    }

    @Operation(summary = "Webhook genérico de bounces e reclamações (cabeçalho X-Nexordem-Segredo)")
    @PostMapping("/retornos")
    public ResponseEntity<Integer> retornos(@RequestHeader(name = "X-Nexordem-Segredo", required = false) String segredo,
            @RequestBody List<RetornosMailingService.Retorno> lista) {
        if (segredoRetornos.isBlank() || segredo == null || !MessageDigest.isEqual(
                segredoRetornos.getBytes(StandardCharsets.UTF_8), segredo.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(retornos.processar(lista));
    }

    @Operation(summary = "Pixel de abertura (só em campanhas com rastreamento de aberturas)")
    @GetMapping("/t/o/{token}.gif")
    public ResponseEntity<byte[]> abertura(@PathVariable String token) {
        rastreamento.abertura(token);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_GIF)
                .header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, max-age=0")
                .body(RastreamentoMailingService.PIXEL);
    }

    @Operation(summary = "Clique rastreado: registra e redireciona para o link original da campanha")
    @GetMapping("/r/{token}/{linkId}")
    public ResponseEntity<Void> clique(@PathVariable String token, @PathVariable Long linkId,
            @RequestHeader(name = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        String url = rastreamento.clique(token, linkId, userAgent);
        if (url == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, url)
                .header(HttpHeaders.CACHE_CONTROL, "no-store").build();
    }
}
