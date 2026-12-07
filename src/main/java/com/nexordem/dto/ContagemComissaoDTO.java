package com.nexordem.dto;

/** Contagens de integrantes APROVADOS (pendentes a parte). */
public record ContagemComissaoDTO(long totalAdvogados, long cargosDiretoriaPreenchidos, long cargosDiretoriaVagos,
        long membrosSemCargo, long estudantesEOuvintes, long pendentes, long totalGeral) {

    public static final ContagemComissaoDTO VAZIA = new ContagemComissaoDTO(0, 0, 4, 0, 0, 0, 0);
}
