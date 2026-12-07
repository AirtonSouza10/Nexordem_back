package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.CriterioDesconto;
import com.nexordem.enumerator.TipoDesconto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Regra de desconto. valor: percentual (ex.: 50 = 50%) ou reais; ignorado na ISENCAO.
 * unidadeId so vale para modelos (regras sem evento): nulo = modelo do sistema todo.
 */
public record RegraDescontoRequestDTO(
        @NotBlank(message = "Informe o nome") @Size(max = 120, message = "Máximo de 120 caracteres") String nome,
        @NotNull(message = "Informe o tipo") TipoDesconto tipo,
        @DecimalMin(value = "0.01", message = "Valor inválido") @Digits(integer = 10, fraction = 2, message = "Valor inválido") BigDecimal valor,
        @NotNull(message = "Informe o critério") CriterioDesconto criterio,
        Long categoriaId,
        @Pattern(regexp = "^[A-Za-z0-9_-]{3,30}$|^$", message = "Cupom: 3 a 30 letras, números, _ ou -") String codigoCupom,
        Long comissaoId,
        @Positive(message = "O limite deve ser maior que zero") Integer limiteUsos,
        LocalDateTime inicioVigencia,
        LocalDateTime fimVigencia,
        Boolean exigeComprovante,
        Boolean cumulativa,
        Integer prioridade,
        Boolean ativo,
        @Size(max = 5000, message = "Máximo de 5000 CPFs") List<String> cpfs,
        Long unidadeId) {
}
