package com.nexordem.mailing.dto;

import java.time.LocalDateTime;
import java.util.Map;

import com.nexordem.mailing.enumerator.BaseLegalLgpd;
import com.nexordem.mailing.enumerator.OrigemContato;
import com.nexordem.mailing.enumerator.StatusContato;

public record ContatoDTO(Long id, Long unidadeId, Long categoriaId, String categoriaNome, String categoriaCor,
        String nome, String email, String telefone, String organizacao, String cargo, String cidade, String uf,
        Long pessoaId, Map<String, String> camposExtras, StatusContato status, BaseLegalLgpd baseLegalLgpd,
        OrigemContato origem, LocalDateTime consentimentoEm, LocalDateTime descadastradoEm,
        String motivoDescadastro, boolean suprimido, LocalDateTime criadoEm, LocalDateTime atualizadoEm) {
}
