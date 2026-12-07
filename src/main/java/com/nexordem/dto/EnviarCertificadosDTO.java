package com.nexordem.dto;

import java.util.List;

import jakarta.validation.constraints.Size;

/** Envia por e-mail os certificados escolhidos ou todos os validos ainda nao enviados. */
public record EnviarCertificadosDTO(@Size(max = 5000) List<Long> certificadoIds, boolean todosNaoEnviados) {
}
