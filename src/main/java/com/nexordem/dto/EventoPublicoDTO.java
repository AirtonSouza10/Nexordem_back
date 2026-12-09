package com.nexordem.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.FuncaoEquipe;
import com.nexordem.enumerator.ModalidadeEvento;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.TipoDesconto;
import com.nexordem.enumerator.TipoEvento;

/**
 * Pagina publica do evento. Nao traz cupons nem listas de CPF; o link de transmissao vai so para os confirmados.
 * unidadeId: unidade organizadora (para o cabecalho com o logotipo dela).
 * situacaoInscricao explica por que as inscricoes nao estao abertas (quando for o caso).
 */
public record EventoPublicoDTO(String slug, String titulo, String descricao, TipoEvento tipo,
        ModalidadeEvento modalidade, StatusEvento status, String motivoCancelamento, LocalDateTime dataInicio,
        LocalDateTime dataFim, String local, String endereco, int cargaHorariaTotal, String unidadeNome,
        String comissaoNome, String bannerUrl, boolean gratuito, BigDecimal valorBase, String loteAtual,
        BigDecimal valorAtual, List<Lote> lotes, List<Desconto> descontos, Integer vagasRestantes,
        boolean permiteListaEspera, LocalDateTime inscricoesAbertura, LocalDateTime inscricoesEncerramento,
        boolean inscricoesAbertas, String situacaoInscricao, List<Sessao> programacao, List<Membro> equipe,
        List<CategoriaParticipanteDTO> categorias, List<PerguntaFormularioDTO> perguntas, boolean temCupons,
        String captchaChaveSite, Long unidadeId) {

    public record Lote(String nome, BigDecimal valor, LocalDateTime inicio, LocalDateTime fim, boolean vigente,
            boolean esgotado) {
    }

    public record Desconto(String nome, TipoDesconto tipo, BigDecimal valor, String quem, boolean exigeComprovante) {
    }

    public record Sessao(String titulo, String descricao, LocalDateTime inicio, LocalDateTime fim, String local,
            int cargaHoraria) {
    }

    public record Membro(String nome, FuncaoEquipe funcao, String funcaoDescricao, String miniCurriculo,
            String fotoUrl, String sessaoTitulo) {
    }
}
