package com.nexordem.hub.publico;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.controller.RequestMappingConstants;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Pagina publica do hub (landing): vitrine de sistemas e "Fale conosco". Sem login. */
@RestController
@RequestMapping(RequestMappingConstants.PUBLICO)
@Tag(name = "Público: hub de sistemas")
@RequiredArgsConstructor
public class PublicoHubController {

    private final PublicoHubService service;

    @Operation(summary = "Sistemas exibidos na página pública")
    @GetMapping("/sistemas")
    public List<PublicoHubDTOs.SistemaPublico> sistemas() {
        return service.sistemas();
    }

    @Operation(summary = "Um sistema da página pública")
    @GetMapping("/sistemas/{codigo}")
    public PublicoHubDTOs.SistemaPublico sistema(@PathVariable String codigo) {
        return service.sistema(codigo);
    }

    @Operation(summary = "Pedido de contato ou de demonstração")
    @PostMapping("/contato")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void contato(@RequestBody @Valid PublicoHubDTOs.ContatoRequest dto, HttpServletRequest request) {
        service.registrarContato(dto, request.getRemoteAddr());
    }
}
