package com.nexordem.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import com.nexordem.dto.AprovacaoDTO;
import com.nexordem.dto.RejeicaoDTO;
import com.nexordem.dto.VinculoResponseDTO;
import com.nexordem.dto.VinculoUpdateDTO;
import com.nexordem.service.VinculoService;

@RestController
@RequestMapping(RequestMappingConstants.VINCULOS)
@Tag(name = "Vínculos")
@RequiredArgsConstructor
public class VinculoController {

    private final VinculoService vinculoService;

    @Operation(summary = "Altera cargo, status de contato e observações")
    @PutMapping("/{id}")
    public VinculoResponseDTO atualizar(@PathVariable Long id, @RequestBody @Valid VinculoUpdateDTO dto) {
        return vinculoService.atualizar(id, dto);
    }

    @Operation(summary = "Remove o integrante da comissão (inativa o vínculo)")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable Long id) {
        vinculoService.remover(id);
    }

    @Operation(summary = "Aprova uma inscrição pendente (pode ajustar o cargo)")
    @PostMapping("/{id}/aprovar")
    public VinculoResponseDTO aprovar(@PathVariable Long id, @RequestBody(required = false) @Valid AprovacaoDTO dto) {
        return vinculoService.aprovar(id, dto);
    }

    @Operation(summary = "Rejeita uma inscrição pendente")
    @PostMapping("/{id}/rejeitar")
    public VinculoResponseDTO rejeitar(@PathVariable Long id, @RequestBody(required = false) @Valid RejeicaoDTO dto) {
        return vinculoService.rejeitar(id, dto == null ? null : dto.motivo());
    }
}
