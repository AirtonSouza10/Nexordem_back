package com.nexordem.dto;

import com.nexordem.enumerator.FuncaoEquipe;

public record EquipeEventoDTO(Long id, Long eventoId, Long pessoaId, String pessoaNome, String pessoaTipoNome,
        String oabNumero, String oabUf, String cpfMascarado, String email, Long sessaoId, String sessaoTitulo,
        FuncaoEquipe funcao, String funcaoDescricao, String miniCurriculo, String fotoUrl,
        boolean exibirNaPaginaPublica, Long usuarioId, String usuarioNome, String usuarioEmail, int ordem) {
}
