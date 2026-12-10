package com.nexordem.mailing.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.mailing.enumerator.StatusCampanha;
import com.nexordem.mailing.enumerator.TipoDestinatario;

import tools.jackson.databind.JsonNode;

/**
 * Campanha completa. {@code pendentes}: destinatarios que ainda nao foram enviados (no disparo em andamento).
 */
public record CampanhaDTO(Long id, Long unidadeId, String nome, String assunto, String preHeader,
        String remetenteNome, String remetenteEmail, String responderPara, Long templateOrigemId,
        JsonNode conteudoJson, String mjml, String html, TipoDestinatario tipoDestinatario,
        List<Categoria> categorias, List<Contato> contatos, String emailAvulso, String nomeAvulso,
        StatusCampanha status, LocalDateTime agendadaPara, boolean rastrearAberturas, boolean rastrearCliques,
        int totalDestinatarios, int totalEnviados, int totalFalhas, int totalIgnorados, int totalAberturas, int totalCliques, int totalDescadastros,
        int pendentes,
        LocalDateTime iniciadaEm, LocalDateTime pausadaEm, LocalDateTime concluidaEm, LocalDateTime criadoEm,
        LocalDateTime atualizadoEm) {

    public record Categoria(Long id, String nome, String cor) {
    }

    public record Contato(Long id, String nome, String email) {
    }
}
