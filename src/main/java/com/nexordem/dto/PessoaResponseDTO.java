package com.nexordem.dto;

import java.time.LocalDateTime;


/** Detalhe: CPF completo (somente para quem tem acesso a pessoa). */
public record PessoaResponseDTO(Long id, String nomeCompleto, String cpf, String oabNumero, String oabUf,
        String email, String telefone, String tipo, String tipoNome, boolean licenciadoOab, String instituicaoEnsino,
        boolean ativo, LocalDateTime criadoEm, LocalDateTime atualizadoEm) {
}
