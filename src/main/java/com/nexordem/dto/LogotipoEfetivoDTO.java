package com.nexordem.dto;

import com.nexordem.enumerator.OrigemLogotipo;
import com.nexordem.enumerator.VarianteLogotipo;

/**
 * Logotipo que vale para uma unidade apos o fallback (unidade -> unidade superior -> cliente -> Nexordem).
 * Com origem NEXORDEM nao ha URL: quem exibe usa o logotipo fixo do Nexordem.
 */
public record LogotipoEfetivoDTO(VarianteLogotipo variante, OrigemLogotipo origem, Long logotipoId, Long unidadeId,
        String nome, String url, String pngUrl, Integer larguraPx, Integer alturaPx) {

    public static LogotipoEfetivoDTO nexordem(VarianteLogotipo variante) {
        return new LogotipoEfetivoDTO(variante, OrigemLogotipo.NEXORDEM, null, null, "Nexordem", null, null, null,
                null);
    }
}
