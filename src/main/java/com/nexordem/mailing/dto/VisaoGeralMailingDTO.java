package com.nexordem.mailing.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.mailing.enumerator.StatusCampanha;

/**
 * Visao geral do mailing da unidade nos ultimos {@code dias}: numeros do periodo, campanhas recentes, proximas
 * agendadas, contatos por categoria e a serie diaria de novos contatos e descadastros.
 */
public record VisaoGeralMailingDTO(int dias, long contatosAtivos, long novosContatos, long descadastros,
        long campanhasEnviadas, long emailsEnviados, double taxaAbertura, double taxaCliques,
        List<CampanhaRecente> recentes, List<CampanhaAgendada> proximas, List<Categoria> categorias,
        List<Dia> serie) {

    public record CampanhaRecente(Long id, String nome, StatusCampanha status, LocalDateTime iniciadaEm,
            long enviados, long aberturas, long cliques, boolean rastrearAberturas, boolean rastrearCliques) {
    }

    public record CampanhaAgendada(Long id, String nome, String assunto, LocalDateTime agendadaPara) {
    }

    public record Categoria(Long id, String nome, String cor, long ativos, long novos) {
    }

    public record Dia(LocalDate dia, long novos, long descadastros) {
    }
}
