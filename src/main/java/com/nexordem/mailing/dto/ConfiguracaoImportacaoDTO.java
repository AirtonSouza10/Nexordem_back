package com.nexordem.mailing.dto;

import java.util.Map;

import com.nexordem.mailing.enumerator.AcaoDuplicado;
import com.nexordem.mailing.enumerator.BaseLegalLgpd;

import jakarta.validation.constraints.NotNull;

/**
 * Como ler a planilha.
 * <ul>
 * <li>{@code mapeamento}: campo (nome, email, telefone, organizacao, cargo, cidade, uf, categoria) -> coluna.</li>
 * <li>{@code extras}: coluna -> chave em camposExtras.</li>
 * <li>{@code categoriaId}: destino padrao (ou de todos, sem coluna "categoria").</li>
 * <li>{@code criarCategorias}: nomes da coluna "categoria" que nao existem viram categorias novas.</li>
 * </ul>
 */
public record ConfiguracaoImportacaoDTO(
        @NotNull Map<String, Integer> mapeamento,
        Map<Integer, String> extras,
        Long categoriaId,
        Boolean criarCategorias,
        @NotNull AcaoDuplicado acaoDuplicado,
        @NotNull(message = "Informe a base legal (LGPD)") BaseLegalLgpd baseLegalLgpd) {
}
