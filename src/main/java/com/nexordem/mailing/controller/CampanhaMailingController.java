package com.nexordem.mailing.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.mailing.dto.AgendarCampanhaDTO;
import com.nexordem.mailing.dto.CampanhaDTO;
import com.nexordem.mailing.dto.CampanhaEnvioDTO;
import com.nexordem.mailing.dto.CampanhaRequestDTO;
import com.nexordem.mailing.dto.CampanhaResumoDTO;
import com.nexordem.mailing.dto.ConfiguracaoMailingDTO;
import com.nexordem.mailing.dto.ContagemDestinatariosDTO;
import com.nexordem.mailing.dto.ConteudoCampanhaDTO;
import com.nexordem.mailing.dto.DestinatariosRequestDTO;
import com.nexordem.mailing.dto.VerificacaoEmailDTO;
import com.nexordem.mailing.enumerator.StatusCampanha;
import com.nexordem.mailing.enumerator.StatusEnvioCampanha;
import com.nexordem.mailing.service.CampanhaMailingService;
import com.nexordem.mailing.service.ConfiguracaoMailingService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(RequestMappingConstants.MAILING)
@Tag(name = "Mailing - campanhas")
@RequiredArgsConstructor
public class CampanhaMailingController {

    private final CampanhaMailingService service;
    private final ConfiguracaoMailingService configuracao;

    @GetMapping("/campanhas")
    public Page<CampanhaResumoDTO> listar(@RequestParam Long unidadeId,
            @RequestParam(required = false) StatusCampanha status, @RequestParam(required = false) String termo,
            @PageableDefault(size = 20, sort = "atualizadoEm", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listar(unidadeId, status, termo, pageable);
    }

    @GetMapping("/campanhas/{id}")
    public CampanhaDTO buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @Operation(summary = "Cria um rascunho (com templateOrigemId, copia o conteúdo do template)")
    @PostMapping("/campanhas")
    @ResponseStatus(HttpStatus.CREATED)
    public CampanhaDTO criar(@RequestBody @Valid CampanhaRequestDTO dto) {
        return service.criar(dto);
    }

    @Operation(summary = "Cria um rascunho a partir de um template da galeria")
    @PostMapping("/campanhas/de-template/{templateId}")
    @ResponseStatus(HttpStatus.CREATED)
    public CampanhaDTO deTemplate(@PathVariable Long templateId, @RequestParam Long unidadeId) {
        return service.criarDeTemplate(templateId, unidadeId);
    }

    @Operation(summary = "Altera configuração e destinatários (rascunho ou agendada)")
    @PutMapping("/campanhas/{id}")
    public CampanhaDTO atualizar(@PathVariable Long id, @RequestBody @Valid CampanhaRequestDTO dto) {
        return service.atualizar(id, dto);
    }

    @Operation(summary = "Salva o conteúdo do editor (rascunho ou agendada)")
    @PutMapping("/campanhas/{id}/conteudo")
    public CampanhaDTO conteudo(@PathVariable Long id, @RequestBody @Valid ConteudoCampanhaDTO dto) {
        return service.salvarConteudo(id, dto);
    }

    @DeleteMapping("/campanhas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }

    @Operation(summary = "Conta quem recebe, descontando descadastrados, bounces, supressão e repetidos")
    @PostMapping("/campanhas/destinatarios/contagem")
    public ContagemDestinatariosDTO contar(@RequestBody @Valid DestinatariosRequestDTO dto) {
        return service.contar(dto);
    }

    @Operation(summary = "Checagens antes do envio (sem descadastro, sem conteúdo ou sem destinatários bloqueiam)")
    @GetMapping("/campanhas/{id}/verificacao")
    public VerificacaoEmailDTO verificar(@PathVariable Long id) {
        return service.verificar(id);
    }

    @Operation(summary = "Destinatários congelados no disparo, com o status de cada um")
    @GetMapping("/campanhas/{id}/destinatarios")
    public Page<CampanhaEnvioDTO> destinatarios(@PathVariable Long id,
            @RequestParam(required = false) StatusEnvioCampanha status, @RequestParam(required = false) String termo,
            @PageableDefault(size = 50, sort = "id") Pageable pageable) {
        return service.destinatarios(id, status, termo, pageable);
    }

    @PostMapping("/campanhas/{id}/enviar")
    public CampanhaDTO enviar(@PathVariable Long id) {
        return service.enviarAgora(id);
    }

    @Operation(summary = "Agenda o envio (horário de Brasília, no futuro)")
    @PostMapping("/campanhas/{id}/agendar")
    public CampanhaDTO agendar(@PathVariable Long id, @RequestBody @Valid AgendarCampanhaDTO dto) {
        return service.agendar(id, dto);
    }

    @PostMapping("/campanhas/{id}/desagendar")
    public CampanhaDTO desagendar(@PathVariable Long id) {
        return service.desagendar(id);
    }

    @PostMapping("/campanhas/{id}/pausar")
    public CampanhaDTO pausar(@PathVariable Long id) {
        return service.pausar(id);
    }

    @PostMapping("/campanhas/{id}/retomar")
    public CampanhaDTO retomar(@PathVariable Long id) {
        return service.retomar(id);
    }

    @PostMapping("/campanhas/{id}/cancelar")
    public CampanhaDTO cancelar(@PathVariable Long id) {
        return service.cancelar(id);
    }

    @PostMapping("/campanhas/{id}/duplicar")
    @ResponseStatus(HttpStatus.CREATED)
    public CampanhaDTO duplicar(@PathVariable Long id) {
        return service.duplicar(id);
    }

    @Operation(summary = "Limites de envio das campanhas da unidade")
    @GetMapping("/configuracao")
    public ConfiguracaoMailingDTO configuracao(@RequestParam Long unidadeId) {
        return configuracao.buscar(unidadeId);
    }

    @PutMapping("/configuracao")
    public ConfiguracaoMailingDTO salvarConfiguracao(@RequestParam Long unidadeId,
            @RequestBody @Valid ConfiguracaoMailingDTO dto) {
        return configuracao.salvar(unidadeId, dto);
    }
}
