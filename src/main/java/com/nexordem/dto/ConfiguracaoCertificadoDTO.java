package com.nexordem.dto;

import java.util.List;
import java.util.UUID;

import com.nexordem.enumerator.CargaEquipe;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Certificados do evento. Template (editor visual) tem precedencia sobre o modelo antigo do mesmo tipo; tipo sem
 * nenhum dos dois usa o dos participantes; nada escolhido = modelo padrao da unidade. Textos nulos = textos padrao.
 */
public record ConfiguracaoCertificadoDTO(Long modeloParticipanteId, Long modeloPalestranteId, Long modeloOrganizadorId,
        @Size(max = 2000) String textoParticipante, @Size(max = 2000) String textoPalestrante,
        @Size(max = 2000) String textoOrganizador, @Valid @Size(max = 4) List<Assinatura> assinaturas,
        boolean incluirVerso, @NotNull CargaEquipe cargaEquipe, boolean emitirAoFinalizar,
        Long templateParticipanteId, Long templatePalestranteId, Long templateOrganizadorId,
        @Size(max = 120, message = "Use até 120 caracteres") String posseMandato) {

    public record Assinatura(@NotBlank(message = "Informe o nome de quem assina") @Size(max = 120) String nome,
            @Size(max = 120) String cargo, UUID arquivoId) {
    }
}
