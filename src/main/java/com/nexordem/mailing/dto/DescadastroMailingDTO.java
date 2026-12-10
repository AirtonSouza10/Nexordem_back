package com.nexordem.mailing.dto;

import java.util.List;

/**
 * Pagina publica de descadastro/preferencias.
 *
 * @param emailMascarado e-mail do destinatario com parte escondida (m***@x.com)
 * @param descadastrado  ja nao recebe e-mails da unidade
 * @param exemplo        link de um e-mail de teste/previa (nao altera nada)
 * @param categorias     areas de interesse que o contato pode escolher (vazio se a unidade nao permite trocar)
 */
public record DescadastroMailingDTO(Long unidadeId, String unidadeNome, String emailMascarado, boolean descadastrado,
        boolean exemplo, Long categoriaAtualId, List<Categoria> categorias) {

    public record Categoria(Long id, String nome, String descricao) {
    }
}
