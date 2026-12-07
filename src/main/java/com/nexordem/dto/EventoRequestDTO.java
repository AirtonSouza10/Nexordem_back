package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nexordem.enumerator.ModalidadeEvento;
import com.nexordem.enumerator.TipoEvento;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Dados gerais do evento. cargaHorariaTotal (minutos) so e usada quando cargaHorariaManual = true;
 * caso contrario e a soma das sessoes. slug vazio = gerado a partir do titulo.
 */
public record EventoRequestDTO(
        @NotNull(message = "Informe a unidade") Long unidadeId,
        Long comissaoId,
        @NotBlank(message = "Informe o título") @Size(max = 200, message = "Máximo de 200 caracteres") String titulo,
        @Pattern(regexp = "^([a-z0-9]+(-[a-z0-9]+)*)?$", message = "Use só letras minúsculas, números e hífens")
        @Size(max = 120, message = "Máximo de 120 caracteres") String slug,
        @Size(max = 100_000, message = "Descrição muito longa") String descricao,
        @NotNull(message = "Informe o tipo") TipoEvento tipo,
        @NotNull(message = "Informe a modalidade") ModalidadeEvento modalidade,
        @Size(max = 200, message = "Máximo de 200 caracteres") String local,
        @Size(max = 300, message = "Máximo de 300 caracteres") String endereco,
        @Size(max = 500, message = "Máximo de 500 caracteres")
        @Pattern(regexp = "^(https?://.+)?$", message = "Informe um link começando com http:// ou https://") String linkTransmissao,
        @NotNull(message = "Informe o início") LocalDateTime dataInicio,
        @NotNull(message = "Informe o término") LocalDateTime dataFim,
        Boolean cargaHorariaManual,
        @Min(value = 0, message = "Carga horária inválida") Integer cargaHorariaTotal,
        @Positive(message = "A capacidade deve ser maior que zero") Integer capacidade,
        Boolean permiteListaEspera,
        LocalDateTime inscricoesAbertura,
        LocalDateTime inscricoesEncerramento,
        Boolean gratuito,
        @DecimalMin(value = "0.00", message = "Valor inválido") @Digits(integer = 10, fraction = 2, message = "Valor inválido") BigDecimal valorBase,
        @Size(max = 5000, message = "Máximo de 5000 caracteres") String instrucoesPagamento,
        @Min(value = 0, message = "Valor inválido") @Max(value = 720, message = "Máximo de 720 horas") Integer horasLimiteCancelamento,
        @Min(value = 0, message = "Entre 0 e 100") @Max(value = 100, message = "Entre 0 e 100") Integer frequenciaMinimaCertificado,
        Boolean publico) {
}
