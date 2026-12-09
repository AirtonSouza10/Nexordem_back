package com.nexordem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.CorFundoLogotipo;
import com.nexordem.enumerator.FormatoLogotipo;
import com.nexordem.enumerator.VarianteLogotipo;

/**
 * Logotipo cadastrado. {@code url} e o arquivo original (SVG sanitizado ou imagem); {@code pngUrl} e a versao
 * para PDF/e-mail. {@code avisos} so vem no upload (ex.: imagem pequena para impressao).
 */
public record LogotipoDTO(Long id, Long unidadeId, String unidadeNome, String nome, VarianteLogotipo variante,
        FormatoLogotipo formato, Integer larguraPx, Integer alturaPx, CorFundoLogotipo corFundoRecomendada,
        boolean padrao, String url, String pngUrl, LocalDateTime criadoEm, List<String> avisos) {
}
