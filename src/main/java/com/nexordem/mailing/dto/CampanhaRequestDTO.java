package com.nexordem.mailing.dto;

import java.util.List;

import com.nexordem.mailing.enumerator.TipoDestinatario;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Configuracao e destinatarios da campanha (o conteudo vai em {@link ConteudoCampanhaDTO}).
 *
 * @param templateOrigemId na criacao, copia o conteudo deste template
 * @param remetenteEmail   remetente verificado da unidade; vazio = endereco padrao do sistema
 * @param emailAvulso      envio individual para quem nao esta nos contatos
 */
public record CampanhaRequestDTO(
        @NotNull Long unidadeId,
        @NotBlank @Size(max = 150) String nome,
        @Size(max = 250) String assunto,
        @Size(max = 250) String preHeader,
        @Size(max = 120) String remetenteNome,
        @Size(max = 150) String remetenteEmail,
        @Email @Size(max = 150) String responderPara,
        @NotNull TipoDestinatario tipoDestinatario,
        List<Long> categoriaIds,
        List<Long> contatoIds,
        @Size(max = 150) String emailAvulso,
        @Size(max = 200) String nomeAvulso,
        Boolean rastrearAberturas,
        Boolean rastrearCliques,
        Long templateOrigemId) {

    public DestinatariosRequestDTO destinatarios() {
        return new DestinatariosRequestDTO(unidadeId, tipoDestinatario, categoriaIds, contatoIds, emailAvulso,
                nomeAvulso);
    }
}
