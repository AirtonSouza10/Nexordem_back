package com.nexordem.mailing.controller;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.service.TemplatesEventoFabrica;
import com.nexordem.mailing.service.TemplatesFabrica;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Imagens e miniaturas dos templates de fabrica (publicas: vao dentro dos e-mails). */
@RestController
@RequestMapping(RequestMappingConstants.PUBLICO + "/mailing/templates")
@Tag(name = "Público - mailing")
public class PublicoMailingController {

    @Operation(summary = "Imagem de exemplo de um template de fábrica")
    @GetMapping("/imagens/{nome:[a-z0-9-]+\\.jpg}")
    public ResponseEntity<byte[]> imagem(@PathVariable String nome) {
        return arquivo("imagens/" + nome);
    }

    @Operation(summary = "Miniatura de um template de fábrica")
    @GetMapping("/miniaturas/{nome:[a-z0-9-]+\\.jpg}")
    public ResponseEntity<byte[]> miniatura(@PathVariable String nome) {
        // os de evento ficam junto dos MJML dos e-mails dos eventos
        return nome.startsWith("evento-") ? arquivo("../../" + TemplatesEventoFabrica.PASTA + "miniaturas/" + nome)
                : arquivo("miniaturas/" + nome);
    }

    private static ResponseEntity<byte[]> arquivo(String caminho) {
        ClassPathResource r = new ClassPathResource(TemplatesFabrica.PASTA + caminho);
        if (!r.exists()) {
            return ResponseEntity.notFound().build();
        }
        try (InputStream in = r.getInputStream()) {
            return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
                    .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                    .header("X-Content-Type-Options", "nosniff").body(in.readAllBytes());
        } catch (IOException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
