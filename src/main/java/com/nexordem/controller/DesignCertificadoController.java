package com.nexordem.controller;

import java.time.Duration;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.certificado.design.ChromiumCertificados;
import com.nexordem.certificado.design.FontesCertificado;
import com.nexordem.certificado.design.Molduras;
import com.nexordem.dto.CertificadoTemplateDTO;
import com.nexordem.dto.CertificadoTemplateDuplicarDTO;
import com.nexordem.dto.CertificadoTemplateRequestDTO;
import com.nexordem.dto.CertificadoTemplateVersaoDTO;
import com.nexordem.dto.DesignCertificadoRequestDTO;
import com.nexordem.dto.FonteCertificadoDTO;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.service.CertificadoTemplateService;
import com.nexordem.service.DesignCertificadoService;
import com.nexordem.service.FonteCertificadoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;

/**
 * Editor visual de certificados: templates (com versoes), previa e PDF de teste no Chromium, arquivos que o editor
 * desenha, paleta, molduras e fontes.
 */
@RestController
@Tag(name = "Editor visual de certificados")
@RequiredArgsConstructor
public class DesignCertificadoController {

    private static final String DESIGN = RequestMappingConstants.MODELOS_CERTIFICADO + "/design";
    private static final String TEMPLATES = RequestMappingConstants.VERSAO + "/certificados/templates";
    private static final String FONTES = RequestMappingConstants.VERSAO + "/certificados/fontes";

    private final DesignCertificadoService service;
    private final CertificadoTemplateService templates;
    private final FonteCertificadoService fontes;
    private final com.nexordem.service.MigracaoModelosCertificadoService migracao;

    /** Modelos antigos: convertidos para o editor visual (com a comparacao), HTML ou pendentes. */
    @GetMapping(TEMPLATES + "/migracao")
    public List<com.nexordem.dto.MigracaoModeloCertificadoDTO> migracao() {
        return migracao.relatorio();
    }

    // ---------------------------------------------------------------- templates

    @Operation(summary = "Templates do editor visual (do sistema e das unidades do usuário)")
    @GetMapping(TEMPLATES)
    public List<CertificadoTemplateDTO> listar() {
        return templates.listar();
    }

    @GetMapping(TEMPLATES + "/{id}")
    public CertificadoTemplateDTO buscar(@PathVariable Long id) {
        return templates.buscar(id);
    }

    @Operation(summary = "Cria um template (versão 1)")
    @PostMapping(TEMPLATES)
    @ResponseStatus(HttpStatus.CREATED)
    public CertificadoTemplateDTO criar(@RequestBody @Valid CertificadoTemplateRequestDTO dto) {
        return templates.criar(dto);
    }

    @Operation(summary = "Salva o template (gera uma versão nova)")
    @PutMapping(TEMPLATES + "/{id}")
    public CertificadoTemplateDTO salvar(@PathVariable Long id, @RequestBody @Valid CertificadoTemplateRequestDTO dto) {
        return templates.salvar(id, dto);
    }

    @GetMapping(TEMPLATES + "/{id}/versoes")
    public List<CertificadoTemplateVersaoDTO> versoes(@PathVariable Long id) {
        return templates.versoes(id);
    }

    @Operation(summary = "Design de uma versão (para a prévia no histórico)")
    @GetMapping(TEMPLATES + "/{id}/versoes/{versao}")
    public JsonNode versao(@PathVariable Long id, @PathVariable int versao) {
        return templates.versao(id, versao);
    }

    @Operation(summary = "Restaura uma versão (vira a versão mais nova)")
    @PostMapping(TEMPLATES + "/{id}/versoes/{versao}/restaurar")
    public CertificadoTemplateDTO restaurar(@PathVariable Long id, @PathVariable int versao) {
        return templates.restaurar(id, versao);
    }

    @Operation(summary = "Duplica o template para uma unidade")
    @PostMapping(TEMPLATES + "/{id}/duplicar")
    @ResponseStatus(HttpStatus.CREATED)
    public CertificadoTemplateDTO duplicar(@PathVariable Long id,
            @RequestBody @Valid CertificadoTemplateDuplicarDTO dto) {
        return templates.duplicar(id, dto);
    }

    @PostMapping(TEMPLATES + "/{id}/ativar")
    public CertificadoTemplateDTO ativar(@PathVariable Long id) {
        return templates.ativar(id, true);
    }

    @PostMapping(TEMPLATES + "/{id}/desativar")
    public CertificadoTemplateDTO desativar(@PathVariable Long id) {
        return templates.ativar(id, false);
    }

    @Operation(summary = "Exclui (arquiva) o template; os do sistema só desativam")
    @DeleteMapping(TEMPLATES + "/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        templates.excluir(id);
    }

    @Operation(summary = "Miniatura (JPEG) da primeira página")
    @GetMapping(TEMPLATES + "/{id}/miniatura")
    public ResponseEntity<byte[]> miniatura(@PathVariable Long id) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
                .header("Cache-Control", "private, max-age=86400").body(templates.miniatura(id));
    }

    // ---------------------------------------------------------------- design

    @Operation(summary = "Design de exemplo (JSON v1): classico, em-branco, em-branco-retrato")
    @GetMapping(DESIGN + "/exemplos/{nome}")
    public JsonNode exemplo(@PathVariable String nome) {
        return service.exemplo(nome);
    }

    @Operation(summary = "Design com os dados de exemplo ou de uma inscrição real (o editor desenha este resultado)")
    @PostMapping(DESIGN + "/previa")
    public JsonNode previa(@RequestBody @Valid DesignCertificadoRequestDTO dto) {
        return service.previa(dto);
    }

    @Operation(summary = "PDF de teste do design (Chromium)")
    @PostMapping(DESIGN + "/pdf")
    public ResponseEntity<byte[]> pdf(@RequestBody @Valid DesignCertificadoRequestDTO dto) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).body(service.pdf(dto));
    }

    @Operation(summary = "Arquivo que o editor desenha: arquivo:uuid, logotipo:chave, moldura:chave:orientacao:cor, fonte:id")
    @GetMapping(DESIGN + "/recurso")
    public ResponseEntity<byte[]> recurso(@RequestParam String ref, @RequestParam(required = false) Long unidadeId) {
        ChromiumCertificados.Recurso r = service.recurso(ref, unidadeId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(r.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(10)).cachePrivate()).body(r.conteudo());
    }

    @Operation(summary = "Paleta da unidade (cores do logotipo e da identidade)")
    @GetMapping(DESIGN + "/paleta")
    public List<String> paleta(@RequestParam(required = false) Long unidadeId) {
        return service.paleta(unidadeId);
    }

    @Operation(summary = "Molduras decorativas prontas")
    @GetMapping(DESIGN + "/molduras")
    public List<Molduras.Moldura> molduras() {
        return service.molduras();
    }

    // ---------------------------------------------------------------- fontes

    @Operation(summary = "Fontes do editor: as embutidas e as enviadas pela unidade")
    @GetMapping(FONTES)
    public List<FonteCertificadoDTO> fontes(@RequestParam(required = false) Long unidadeId) {
        return fontes.listar(unidadeId);
    }

    @Operation(summary = "Envia uma fonte da unidade (TTF, OTF, WOFF ou WOFF2), com o aceite da licença")
    @PostMapping(path = FONTES, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FonteCertificadoDTO enviarFonte(@RequestParam Long unidadeId, @RequestParam String familia,
            @RequestParam(defaultValue = "400") int peso, @RequestParam(defaultValue = "normal") String estilo,
            @RequestParam(defaultValue = "false") boolean aceiteLicenca, @RequestPart("arquivo") MultipartFile arquivo) {
        return fontes.enviar(unidadeId, familia, peso, estilo, aceiteLicenca, arquivo);
    }

    @DeleteMapping(FONTES + "/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirFonte(@PathVariable Long id) {
        fontes.excluir(id);
    }

    @Operation(summary = "Fonte embutida do editor de certificados (SIL OFL)")
    @GetMapping(RequestMappingConstants.PUBLICO + "/certificados/fontes/{arquivo}")
    public ResponseEntity<byte[]> fonte(@PathVariable String arquivo) {
        byte[] conteudo = FontesCertificado.conteudo(arquivo);
        if (conteudo == null) {
            throw new RecursoNaoEncontradoException("Fonte", arquivo);
        }
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("font/woff2"))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic()).body(conteudo);
    }
}
