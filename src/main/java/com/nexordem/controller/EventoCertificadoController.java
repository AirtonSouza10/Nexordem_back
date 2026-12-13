package com.nexordem.controller;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.dto.CertificadoResumoDTO;
import com.nexordem.dto.ConfiguracaoCertificadoDTO;
import com.nexordem.dto.EmissaoCertificadosDTO;
import com.nexordem.dto.EmitirCertificadosDTO;
import com.nexordem.dto.EnviarCertificadosDTO;
import com.nexordem.dto.PainelCertificadosDTO;
import com.nexordem.dto.ResultadoEnvioCertificadosDTO;
import com.nexordem.dto.RevogarCertificadoDTO;
import com.nexordem.enumerator.TipoCertificado;
import com.nexordem.service.CertificadoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Certificados do evento: configuracao (gestao) e emissao, reemissao, revogacao e envio (organizacao). */
@RestController
@RequestMapping(RequestMappingConstants.EVENTOS + "/{eventoId}/certificados")
@Tag(name = "Eventos: certificados")
@RequiredArgsConstructor
public class EventoCertificadoController {

    private final CertificadoService service;
    private final com.nexordem.service.CertificadoTemplateService templates;

    /** Copia o modelo do tipo para este evento (editada no editor visual) e passa a usa-la. */
    @PostMapping("/personalizacao/{tipo}")
    public com.nexordem.dto.CertificadoTemplateDTO personalizar(@PathVariable Long eventoId,
            @PathVariable com.nexordem.enumerator.TipoCertificado tipo) {
        return templates.personalizarParaEvento(eventoId, tipo);
    }

    /** Volta o tipo ao modelo de origem (a copia do evento e arquivada). */
    @org.springframework.web.bind.annotation.DeleteMapping("/personalizacao/{tipo}")
    public ResponseEntity<Void> voltar(@PathVariable Long eventoId,
            @PathVariable com.nexordem.enumerator.TipoCertificado tipo) {
        templates.voltarAoModelo(eventoId, tipo);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/configuracao")
    public ConfiguracaoCertificadoDTO configuracao(@PathVariable Long eventoId) {
        return service.configuracao(eventoId);
    }

    @PutMapping("/configuracao")
    public ConfiguracaoCertificadoDTO salvar(@PathVariable Long eventoId,
            @RequestBody @Valid ConfiguracaoCertificadoDTO dto) {
        return service.salvarConfiguracao(eventoId, dto);
    }

    @Operation(summary = "Envia a imagem de uma assinatura (PNG, JPG ou WebP, até 1 MB)")
    @PostMapping(path = "/assinaturas", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, UUID> assinatura(@PathVariable Long eventoId, @RequestPart("arquivo") MultipartFile arquivo) {
        return Map.of("id", service.receberAssinatura(eventoId, arquivo));
    }

    @GetMapping("/assinaturas/{arquivoId}")
    public ResponseEntity<byte[]> verAssinatura(@PathVariable Long eventoId, @PathVariable UUID arquivoId) {
        CertificadoService.Pdf a = service.assinatura(eventoId, arquivoId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(a.nome())).body(a.conteudo());
    }

    @Operation(summary = "PDF de exemplo com a configuração enviada (sem salvar)")
    @PostMapping("/pre-visualizar")
    public ResponseEntity<byte[]> previsualizar(@PathVariable Long eventoId,
            @RequestParam(defaultValue = "PARTICIPANTE") TipoCertificado tipo,
            @RequestBody @Valid ConfiguracaoCertificadoDTO dto) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .body(service.previsualizar(eventoId, tipo, dto));
    }

    @Operation(summary = "Quem tem direito, frequência, certificados emitidos e a última emissão em lote")
    @GetMapping
    public PainelCertificadosDTO painel(@PathVariable Long eventoId) {
        return service.painel(eventoId);
    }

    @Operation(summary = "Inicia a emissão em lote (em segundo plano); acompanhe pelo GET /emissoes/{id}")
    @PostMapping("/emissoes")
    public EmissaoCertificadosDTO emitir(@PathVariable Long eventoId, @RequestBody @Valid EmitirCertificadosDTO dto) {
        return service.emitir(eventoId, dto);
    }

    @GetMapping("/emissoes/{id}")
    public EmissaoCertificadosDTO emissao(@PathVariable Long eventoId, @PathVariable Long id) {
        return service.emissao(eventoId, id);
    }

    @Operation(summary = "Emite o certificado de um inscrito ou de um integrante da equipe")
    @PostMapping("/emitir-um")
    public CertificadoResumoDTO emitirUm(@PathVariable Long eventoId, @RequestBody CertificadoService.Alvo alvo) {
        return service.emitirUm(eventoId, alvo);
    }

    @Operation(summary = "Gera nova versão com os dados atuais; a anterior deixa de valer")
    @PostMapping("/{id}/reemitir")
    public CertificadoResumoDTO reemitir(@PathVariable Long eventoId, @PathVariable Long id) {
        return service.reemitir(eventoId, id);
    }

    @Operation(summary = "Termo de posse: revoga os termos de quem não tem presença registrada no evento")
    @PostMapping("/revogar-ausentes")
    public com.nexordem.dto.RevogacaoAusentesDTO revogarAusentes(@PathVariable Long eventoId) {
        return service.revogarAusentes(eventoId);
    }

    @PostMapping("/{id}/revogar")
    public CertificadoResumoDTO revogar(@PathVariable Long eventoId, @PathVariable Long id,
            @RequestBody @Valid RevogarCertificadoDTO dto) {
        return service.revogar(eventoId, id, dto.motivo());
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable Long eventoId, @PathVariable Long id) {
        CertificadoService.Pdf p = service.pdf(eventoId, id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(p.nome()).build().toString())
                .body(p.conteudo());
    }

    @Operation(summary = "Todos os certificados válidos em um ZIP")
    @GetMapping("/zip")
    public void zip(@PathVariable Long eventoId, HttpServletResponse resposta) throws IOException {
        List<CertificadoService.ItemZip> itens = service.itensZip(eventoId);
        resposta.setContentType("application/zip");
        resposta.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("certificados-evento-" + eventoId + ".zip").build().toString());
        service.escreverZip(itens, resposta.getOutputStream());
    }

    @Operation(summary = "Envia por e-mail (com o PDF anexo) os escolhidos ou os ainda não enviados")
    @PostMapping("/enviar")
    public ResultadoEnvioCertificadosDTO enviar(@PathVariable Long eventoId,
            @RequestBody @Valid EnviarCertificadosDTO dto) {
        return service.enviar(eventoId, dto);
    }
}
