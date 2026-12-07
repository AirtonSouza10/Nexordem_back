package com.nexordem.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.dto.InscricaoEventoDTO;
import com.nexordem.dto.PagamentoDTO;
import com.nexordem.dto.PagamentoRequestDTO;
import com.nexordem.entidade.Arquivo;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.Pagamento;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.FormaPagamento;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.enumerator.StatusPagamento;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.pagamento.GatewayPagamento;
import com.nexordem.repository.PagamentoRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.security.EventoAcessoService;

import lombok.RequiredArgsConstructor;

/**
 * Pagamentos registrados manualmente. Confirmar um pagamento faz a inscricao andar (normalmente para
 * CONFIRMADA); estornar a devolve para PENDENTE_PAGAMENTO.
 */
@Service
@RequiredArgsConstructor
public class PagamentoEventoService {

    private static final String ENTIDADE = "Pagamento";

    private final PagamentoRepository repository;
    private final InscricaoEventoService inscricoes;
    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final EscopoUnidadeService escopo;
    private final ArquivoService arquivos;
    private final AuditoriaService auditoria;
    private final GatewayPagamento gateway;

    /** A equipe registra um pagamento recebido; ele ja entra confirmado. */
    @Transactional
    public InscricaoEventoDTO registrar(Long eventoId, Long inscricaoId, PagamentoRequestDTO dto,
            MultipartFile comprovante) {
        inscricoes.travarParaEquipe(eventoId);
        InscricaoEvento i = inscricoes.carregar(eventoId, inscricaoId);
        exigirPagavel(i);
        Pagamento pg = new Pagamento();
        pg.setInscricao(i);
        pg.setValor(dto.valor());
        pg.setForma(dto.forma());
        pg.setObservacao(dto.observacao() == null || dto.observacao().isBlank() ? null : dto.observacao().trim());
        pg.setComprovante(comprovante == null || comprovante.isEmpty() ? null
                : arquivos.receber(comprovante, TipoUpload.IMAGEM_OU_PDF, false));
        pg.setGateway(gateway.nome());
        confirmarPagamento(pg);
        repository.saveAndFlush(pg);
        auditoria.registrar(ENTIDADE, pg.getId(), AcaoAuditoria.APROVACAO, null, inscricoes.toDTO(pg));
        inscricoes.reavaliar(i);
        return inscricoes.toDetalhe(i);
    }

    /** Confirma um pagamento enviado pelo participante (comprovante de PIX etc.). */
    @Transactional
    public InscricaoEventoDTO confirmar(Long eventoId, Long inscricaoId, Long pagamentoId) {
        inscricoes.travarParaEquipe(eventoId);
        InscricaoEvento i = inscricoes.carregar(eventoId, inscricaoId);
        Pagamento pg = carregar(i, pagamentoId);
        if (pg.getStatus() != StatusPagamento.PENDENTE) {
            throw new NegocioException("PAGAMENTO_NAO_PENDENTE", "Só pagamentos pendentes podem ser confirmados.");
        }
        exigirPagavel(i);
        PagamentoDTO antes = inscricoes.toDTO(pg);
        confirmarPagamento(pg);
        repository.saveAndFlush(pg);
        auditoria.registrar(ENTIDADE, pg.getId(), AcaoAuditoria.APROVACAO, antes, inscricoes.toDTO(pg));
        inscricoes.reavaliar(i);
        return inscricoes.toDetalhe(i);
    }

    /** Recusa um comprovante de pagamento enviado pelo participante (ex.: valor errado). */
    @Transactional
    public InscricaoEventoDTO recusar(Long eventoId, Long inscricaoId, Long pagamentoId, String motivo) {
        inscricoes.travarParaEquipe(eventoId);
        InscricaoEvento i = inscricoes.carregar(eventoId, inscricaoId);
        Pagamento pg = carregar(i, pagamentoId);
        if (pg.getStatus() != StatusPagamento.PENDENTE) {
            throw new NegocioException("PAGAMENTO_NAO_PENDENTE", "Só pagamentos pendentes podem ser recusados.");
        }
        PagamentoDTO antes = inscricoes.toDTO(pg);
        pg.setStatus(StatusPagamento.CANCELADO);
        pg.setObservacao(motivo == null || motivo.isBlank() ? pg.getObservacao() : motivo.trim());
        repository.saveAndFlush(pg);
        auditoria.registrar(ENTIDADE, pg.getId(), AcaoAuditoria.REJEICAO, antes, inscricoes.toDTO(pg));
        return inscricoes.toDetalhe(i);
    }

    /** Estorna um pagamento confirmado: a inscricao volta a ficar pendente de pagamento. */
    @Transactional
    public InscricaoEventoDTO estornar(Long eventoId, Long inscricaoId, Long pagamentoId, String motivo) {
        inscricoes.travarParaEquipe(eventoId);
        InscricaoEvento i = inscricoes.carregar(eventoId, inscricaoId);
        Pagamento pg = carregar(i, pagamentoId);
        if (pg.getStatus() != StatusPagamento.CONFIRMADO) {
            throw new NegocioException("PAGAMENTO_NAO_CONFIRMADO", "Só pagamentos confirmados podem ser estornados.");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new NegocioException("MOTIVO_OBRIGATORIO", "Informe o motivo do estorno.");
        }
        PagamentoDTO antes = inscricoes.toDTO(pg);
        pg.setStatus(StatusPagamento.ESTORNADO);
        pg.setObservacao(motivo.trim());
        repository.saveAndFlush(pg);
        auditoria.registrar(ENTIDADE, pg.getId(), AcaoAuditoria.INATIVACAO, antes, inscricoes.toDTO(pg));
        inscricoes.reavaliar(i);
        return inscricoes.toDetalhe(i);
    }

    @Transactional(readOnly = true)
    public Arquivo comprovante(Long eventoId, Long inscricaoId, Long pagamentoId) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        Pagamento pg = carregar(inscricoes.carregar(eventoId, inscricaoId), pagamentoId);
        if (pg.getComprovante() == null) {
            throw new RecursoNaoEncontradoException("Comprovante", pagamentoId);
        }
        return (Arquivo) org.hibernate.Hibernate.unproxy(pg.getComprovante());
    }

    /** O participante envia o comprovante pela consulta da inscricao; fica PENDENTE ate a equipe conferir. */
    @Transactional
    public void enviarPeloParticipante(InscricaoEvento i, MultipartFile comprovante) {
        exigirPagavel(i);
        if (repository.findByInscricaoIdOrderByCriadoEmDescIdDesc(i.getId()).stream()
                .anyMatch(p -> p.getStatus() == StatusPagamento.PENDENTE)) {
            throw new NegocioException("PAGAMENTO_EM_ANALISE",
                    "Já existe um comprovante em análise. Aguarde a conferência da organização.");
        }
        Pagamento pg = new Pagamento();
        pg.setInscricao(i);
        pg.setValor(i.getValorFinal());
        pg.setForma(FormaPagamento.PIX);
        pg.setStatus(StatusPagamento.PENDENTE);
        pg.setEnviadoPeloParticipante(true);
        pg.setComprovante(arquivos.receber(comprovante, TipoUpload.IMAGEM_OU_PDF, false));
        repository.saveAndFlush(pg);
        auditoria.registrar(ENTIDADE, pg.getId(), AcaoAuditoria.CRIACAO, null, inscricoes.toDTO(pg));
    }

    // ------------------------------------------------------------------

    private void confirmarPagamento(Pagamento pg) {
        pg.setStatus(StatusPagamento.CONFIRMADO);
        pg.setConfirmadoPor(escopo.usuarioLogado().getId());
        pg.setConfirmadoEm(LocalDateTime.now());
    }

    private static void exigirPagavel(InscricaoEvento i) {
        if (i.getStatus() == StatusInscricao.LISTA_ESPERA) {
            throw new NegocioException("LISTA_ESPERA", "Inscrições na lista de espera ainda não recebem pagamento.");
        }
        if (!i.getStatus().isAtiva()) {
            throw new NegocioException("INSCRICAO_ENCERRADA", "Esta inscrição está cancelada ou recusada.");
        }
        if (i.getValorFinal().signum() == 0) {
            throw new NegocioException("SEM_VALOR", "Esta inscrição não tem valor a pagar.");
        }
    }

    private Pagamento carregar(InscricaoEvento i, Long pagamentoId) {
        return repository.findById(pagamentoId).filter(p -> p.getInscricao().getId().equals(i.getId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pagamento", pagamentoId));
    }
}
