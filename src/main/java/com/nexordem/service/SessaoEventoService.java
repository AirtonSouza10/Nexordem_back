package com.nexordem.service;

import java.time.Duration;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.SessaoEventoDTO;
import com.nexordem.dto.SessaoEventoRequestDTO;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.SessaoEvento;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.SessaoEventoRepository;
import com.nexordem.security.EventoAcessoService;

import lombok.RequiredArgsConstructor;

/** Programacao do evento. Cada alteracao recalcula a carga horaria total (se nao for manual). */
@Service
@RequiredArgsConstructor
public class SessaoEventoService {

    private static final String ENTIDADE = "SessaoEvento";

    private final SessaoEventoRepository repository;
    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final AuditoriaService auditoria;
    private final com.nexordem.repository.PresencaRepository presencas;

    @Transactional(readOnly = true)
    public List<SessaoEventoDTO> listar(Long eventoId) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirCheckin(evento);
        return repository.findByEventoIdOrderByOrdemAscInicioAscIdAsc(eventoId).stream().map(SessaoEventoService::toDTO)
                .toList();
    }

    @Transactional
    public SessaoEventoDTO criar(Long eventoId, SessaoEventoRequestDTO dto) {
        Evento evento = editavel(eventoId);
        SessaoEvento s = new SessaoEvento();
        s.setEvento(evento);
        preencher(s, dto, (int) repository.countByEventoId(eventoId) + 1);
        repository.save(s);
        eventoService.recalcularCargaHoraria(evento);
        SessaoEventoDTO resposta = toDTO(s);
        auditoria.registrar(ENTIDADE, s.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public SessaoEventoDTO atualizar(Long eventoId, Long id, SessaoEventoRequestDTO dto) {
        Evento evento = editavel(eventoId);
        SessaoEvento s = carregar(eventoId, id);
        SessaoEventoDTO antes = toDTO(s);
        preencher(s, dto, s.getOrdem());
        repository.saveAndFlush(s);
        eventoService.recalcularCargaHoraria(evento);
        SessaoEventoDTO depois = toDTO(s);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public void excluir(Long eventoId, Long id) {
        Evento evento = editavel(eventoId);
        SessaoEvento s = carregar(eventoId, id);
        if (presencas.existsBySessaoId(id)) {
            throw new NegocioException("SESSAO_COM_PRESENCAS",
                    "Esta sessão já tem presenças registradas. Remova as presenças antes de excluí-la.");
        }
        SessaoEventoDTO antes = toDTO(s);
        repository.delete(s);
        repository.flush();
        eventoService.recalcularCargaHoraria(evento);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    // ------------------------------------------------------------------

    private Evento editavel(Long eventoId) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirGestao(evento);
        if (evento.getStatus().isEncerrado()) {
            throw new NegocioException("EVENTO_ENCERRADO",
                    "A programação de eventos finalizados ou cancelados não pode ser alterada.");
        }
        return evento;
    }

    private SessaoEvento carregar(Long eventoId, Long id) {
        return repository.findById(id).filter(s -> s.getEvento().getId().equals(eventoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Sessão", id));
    }

    private static void preencher(SessaoEvento s, SessaoEventoRequestDTO dto, int ordemPadrao) {
        if (!dto.fim().isAfter(dto.inicio())) {
            throw new NegocioException("DATAS_INVALIDAS", "O término da sessão deve ser depois do início.");
        }
        int duracao = (int) Duration.between(dto.inicio(), dto.fim()).toMinutes();
        s.setTitulo(dto.titulo().trim());
        s.setDescricao(dto.descricao() == null || dto.descricao().isBlank() ? null : dto.descricao().trim());
        s.setInicio(dto.inicio());
        s.setFim(dto.fim());
        s.setLocal(dto.local() == null || dto.local().isBlank() ? null : dto.local().trim());
        s.setCargaHoraria(dto.cargaHoraria() == null ? duracao : dto.cargaHoraria());
        s.setOrdem(dto.ordem() == null ? ordemPadrao : dto.ordem());
    }

    static SessaoEventoDTO toDTO(SessaoEvento s) {
        return new SessaoEventoDTO(s.getId(), s.getEvento().getId(), s.getTitulo(), s.getDescricao(), s.getInicio(),
                s.getFim(), s.getLocal(), s.getCargaHoraria(), s.getOrdem());
    }
}
