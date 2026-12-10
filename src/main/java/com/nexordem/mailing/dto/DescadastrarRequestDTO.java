package com.nexordem.mailing.dto;

import jakarta.validation.constraints.Size;

public record DescadastrarRequestDTO(@Size(max = 300) String motivo) {
}
