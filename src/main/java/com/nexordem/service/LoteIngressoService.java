package com.nexordem.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.LoteIngressoDTO;
import com.nexordem.dto.LoteIngressoRequestDTO;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.LoteIngresso;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.LoteIngressoRepository;
import com.nexordem.security.EventoAcessoService;

import lombok.RequiredArgsConstructor;

/** Lotes de ingresso (preco por periodo). Sem lotes, vale o valor base do evento. */
@Service
@RequiredArgsConstructor
public class LoteIngressoService {

    private static final String ENTIDADE = "LoteIngresso";

    private final LoteIngressoRepository repository;
    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final AuditoriaService auditoria;
    private final CalculadoraPrecoService calculadora;

    @Transactional(readOnly = true)
    public List<LoteIngressoDTO> listar(Long eventoId) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirOrganizacao(evento);
        Map<Long, Long> vendidos = calculadora.vendidosPorLote(eventoId);
        LocalDateTime agora = LocalDateTime.now();
        return repository.findByEventoIdOrderByOrdemAscInicioVigenciaAscIdAsc(eventoId).stream()
                .map(l -> toDTO(l, vendidos.getOrDefault(l.getId(), 0L), agora)).toList();
    }

    @Transactional
    public LoteIngressoDTO criar(Long eventoId, LoteIngressoRequestDTO dto) {
        Evento evento = editavel(eventoId);
        LoteIngresso l = new LoteIngresso();
        l.setEvento(evento);
        preencher(l, dto, repository.findByEventoIdOrderByOrdemAscInicioVigenciaAscIdAsc(eventoId).size() + 1);
        repository.saveAndFlush(l);
        LoteIngressoDTO resposta = toDTO(l, 0, LocalDateTime.now());
        auditoria.registrar(ENTIDADE, l.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public LoteIngressoDTO atualizar(Long eventoId, Long id, LoteIngressoRequestDTO dto) {
        editavel(eventoId);
        LoteIngresso l = carregar(eventoId, id);
        long vendidos = calculadora.vendidosPorLote(eventoId).getOrDefault(id, 0L);
        LocalDateTime agora = LocalDateTime.now();
        LoteIngressoDTO antes = toDTO(l, vendidos, agora);
        preencher(l, dto, l.getOrdem());
        if (l.getQuantidadeMaxima() != null && l.getQuantidadeMaxima() < vendidos) {
            throw new NegocioException("QUANTIDADE_ABAIXO_VENDIDOS",
                    "Este lote já tem " + vendidos + " inscrições: a quantidade não pode ser menor.");
        }
        repository.saveAndFlush(l);
        LoteIngressoDTO depois = toDTO(l, vendidos, agora);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public void excluir(Long eventoId, Long id) {
        editavel(eventoId);
        LoteIngresso l = carregar(eventoId, id);
        long vendidos = calculadora.vendidosPorLote(eventoId).getOrDefault(id, 0L);
        if (vendidos > 0) {
            throw new NegocioException("LOTE_EM_USO",
                    "Este lote já tem inscrições. Encerre a vigência dele em vez de excluir.");
        }
        LoteIngressoDTO antes = toDTO(l, 0, LocalDateTime.now());
        repository.delete(l);
        repository.flush();
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    // ------------------------------------------------------------------

    private Evento editavel(Long eventoId) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirGestao(evento);
        if (evento.getStatus().isEncerrado()) {
            throw new NegocioException("EVENTO_ENCERRADO",
                    "Os preços de eventos finalizados ou cancelados não podem ser alterados.");
        }
        return evento;
    }

    private LoteIngresso carregar(Long eventoId, Long id) {
        return repository.findById(id).filter(l -> l.getEvento().getId().equals(eventoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Lote", id));
    }

    private static void preencher(LoteIngresso l, LoteIngressoRequestDTO dto, int ordemPadrao) {
        if (dto.inicioVigencia() != null && dto.fimVigencia() != null
                && !dto.fimVigencia().isAfter(dto.inicioVigencia())) {
            throw new NegocioException("DATAS_INVALIDAS", "O fim da vigência deve ser depois do início.");
        }
        l.setNome(dto.nome().trim());
        l.setValor(dto.valor());
        l.setInicioVigencia(dto.inicioVigencia());
        l.setFimVigencia(dto.fimVigencia());
        l.setQuantidadeMaxima(dto.quantidadeMaxima());
        l.setOrdem(dto.ordem() == null ? ordemPadrao : dto.ordem());
    }

    static LoteIngressoDTO toDTO(LoteIngresso l, long vendidos, LocalDateTime agora) {
        boolean vigente = (l.getInicioVigencia() == null || !agora.isBefore(l.getInicioVigencia()))
                && (l.getFimVigencia() == null || !agora.isAfter(l.getFimVigencia()));
        return new LoteIngressoDTO(l.getId(), l.getEvento().getId(), l.getNome(), l.getValor(), l.getInicioVigencia(),
                l.getFimVigencia(), l.getQuantidadeMaxima(), l.getOrdem(), vendidos, vigente);
    }
}
