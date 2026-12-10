package com.nexordem.mailing.dto;

import java.util.List;

/**
 * Contagem da lista: {@code total} e quem recebe de fato; o resto fica de fora.
 *
 * @param selecionados contatos/e-mails encontrados antes de descontar
 * @param suprimidos   e-mails na lista de supressao da unidade
 * @param duplicados   mesmo e-mail mais de uma vez
 * @param invalidos    e-mail mal escrito ou contato com status INVALIDO
 */
public record ContagemDestinatariosDTO(int total, int selecionados, int descadastrados, int bounces, int invalidos,
        int suprimidos, int duplicados, List<PorCategoria> porCategoria) {

    public record PorCategoria(Long categoriaId, String nome, String cor, int total) {
    }
}
