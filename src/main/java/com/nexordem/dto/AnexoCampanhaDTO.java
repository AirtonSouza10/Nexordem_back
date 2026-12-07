package com.nexordem.dto;

import java.util.UUID;

public record AnexoCampanhaDTO(UUID id, String nome, String contentType, long tamanho) {
}
