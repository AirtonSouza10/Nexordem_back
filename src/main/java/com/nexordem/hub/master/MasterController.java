package com.nexordem.hub.master;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.nexordem.controller.RequestMappingConstants;
import com.nexordem.dto.AuditoriaPlataformaDTO;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.PapelPlataforma;
import com.nexordem.enumerator.SituacaoEmpresa;
import com.nexordem.service.AuditoriaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Painel do administrador master (dono da plataforma). */
@RestController
@RequestMapping(RequestMappingConstants.VERSAO + "/master")
@Tag(name = "Hub: administrador master")
@PreAuthorize("hasRole('ADMIN_MASTER')")
@RequiredArgsConstructor
public class MasterController {

    private final MasterService service;
    private final AuditoriaService auditoria;

    @Operation(summary = "Empresas (busca por nome, identificador ou CNPJ)")
    @GetMapping("/empresas")
    public Page<MasterDTOs.EmpresaResumo> empresas(@RequestParam(required = false) String busca,
            @RequestParam(required = false) SituacaoEmpresa situacao, @PageableDefault(size = 20) Pageable pageable) {
        return service.listar(busca, situacao, pageable);
    }

    @Operation(summary = "Empresa com sistemas e administradores")
    @GetMapping("/empresas/{id}")
    public MasterDTOs.Empresa empresa(@PathVariable Long id) {
        return service.buscar(id);
    }

    @Operation(summary = "Cria empresa (com os cadastros base: tipos de pessoa e categorias)")
    @PostMapping("/empresas")
    @ResponseStatus(HttpStatus.CREATED)
    public MasterDTOs.Empresa criar(@RequestBody @Valid MasterDTOs.EmpresaRequest dto) {
        return service.criar(dto);
    }

    @PutMapping("/empresas/{id}")
    public MasterDTOs.Empresa atualizar(@PathVariable Long id, @RequestBody @Valid MasterDTOs.EmpresaRequest dto) {
        return service.atualizar(id, dto);
    }

    @Operation(summary = "Suspende ou reativa a empresa")
    @PatchMapping("/empresas/{id}/situacao")
    public MasterDTOs.Empresa situacao(@PathVariable Long id, @RequestBody @Valid MasterDTOs.SituacaoRequest dto) {
        return service.alterarSituacao(id, dto.situacao());
    }

    @Operation(summary = "Libera o sistema para a empresa (vigência opcional)")
    @PutMapping("/empresas/{id}/sistemas/{codigo}")
    public MasterDTOs.Empresa liberar(@PathVariable Long id, @PathVariable String codigo,
            @RequestBody(required = false) MasterDTOs.LiberacaoRequest dto) {
        return service.liberarSistema(id, codigo, dto);
    }

    @Operation(summary = "Retira o sistema (bloqueia o acesso, não apaga dados)")
    @DeleteMapping("/empresas/{id}/sistemas/{codigo}")
    public MasterDTOs.Empresa retirar(@PathVariable Long id, @PathVariable String codigo) {
        return service.retirarSistema(id, codigo);
    }

    @Operation(summary = "Cria administrador da empresa")
    @PostMapping("/empresas/{id}/administradores")
    @ResponseStatus(HttpStatus.CREATED)
    public MasterDTOs.Administrador criarAdministrador(@PathVariable Long id,
            @RequestBody @Valid MasterDTOs.AdministradorRequest dto) {
        return service.criarAdministrador(id, dto);
    }

    @Operation(summary = "Redefine a senha do administrador")
    @PutMapping("/empresas/{id}/administradores/{usuarioId}/senha")
    public MasterDTOs.Administrador senha(@PathVariable Long id, @PathVariable Long usuarioId,
            @RequestBody @Valid MasterDTOs.SenhaRequest dto) {
        return service.redefinirSenha(id, usuarioId, dto.senha());
    }

    @Operation(summary = "Ativa ou desativa o administrador")
    @PatchMapping("/empresas/{id}/administradores/{usuarioId}/status")
    public MasterDTOs.Administrador status(@PathVariable Long id, @PathVariable Long usuarioId,
            @RequestBody @Valid MasterDTOs.AtivoRequest dto) {
        return service.alterarAdministrador(id, usuarioId, dto.ativo());
    }

    @Operation(summary = "Catálogo de sistemas")
    @GetMapping("/sistemas")
    public List<MasterDTOs.Sistema> sistemas() {
        return service.sistemas();
    }

    @Operation(summary = "Edita textos, ícone, vitrine e situação de um sistema")
    @PutMapping("/sistemas/{id}")
    public MasterDTOs.Sistema atualizarSistema(@PathVariable Long id, @RequestBody @Valid MasterDTOs.SistemaRequest dto) {
        return service.atualizarSistema(id, dto);
    }

    @Operation(summary = "Auditoria das ações do master e dos administradores das empresas, mais recentes primeiro")
    @GetMapping("/auditoria")
    public Page<AuditoriaPlataformaDTO> auditoria(@RequestParam(required = false) PapelPlataforma autor,
            @RequestParam(required = false) Long empresaId, @RequestParam(required = false) String entidade,
            @RequestParam(required = false) AcaoAuditoria acao,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @PageableDefault(size = 20) Pageable pageable) {
        return auditoria.listarDosAdministradores(autor, empresaId, entidade, acao, de, ate, pageable);
    }

    @Operation(summary = "Nomes de entidades com registros (para o filtro da auditoria)")
    @GetMapping("/auditoria/entidades")
    public List<String> entidadesAuditadas() {
        return auditoria.todasAsEntidades();
    }
}
