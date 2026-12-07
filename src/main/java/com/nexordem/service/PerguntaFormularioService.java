package com.nexordem.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.InscricaoEventoDTO;
import com.nexordem.dto.PerguntaFormularioDTO;
import com.nexordem.dto.PerguntaFormularioRequestDTO;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.PerguntaFormulario;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.TipoPergunta;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.PerguntaFormularioRepository;
import com.nexordem.security.EventoAcessoService;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Perguntas extras do formulario de inscricao e validacao das respostas. */
@Service
@RequiredArgsConstructor
public class PerguntaFormularioService {

    private static final String ENTIDADE = "PerguntaFormulario";
    private static final int MAX_RESPOSTA = 1000;

    private final PerguntaFormularioRepository repository;
    private final EventoService eventoService;
    private final EventoAcessoService acesso;
    private final AuditoriaService auditoria;
    private final ObjectMapper json;

    @Transactional(readOnly = true)
    public List<PerguntaFormularioDTO> listar(Long eventoId) {
        acesso.exigirOrganizacao(eventoService.carregar(eventoId));
        return doEvento(eventoId);
    }

    /** Sem checagem de permissao: usado pela pagina publica e internamente. */
    @Transactional(readOnly = true)
    public List<PerguntaFormularioDTO> doEvento(Long eventoId) {
        return repository.findByEventoIdOrderByOrdemAscIdAsc(eventoId).stream().map(this::toDTO).toList();
    }

    @Transactional
    public PerguntaFormularioDTO criar(Long eventoId, PerguntaFormularioRequestDTO dto) {
        Evento evento = editavel(eventoId);
        PerguntaFormulario p = new PerguntaFormulario();
        p.setEvento(evento);
        preencher(p, dto, repository.findByEventoIdOrderByOrdemAscIdAsc(eventoId).size() + 1);
        repository.saveAndFlush(p);
        PerguntaFormularioDTO r = toDTO(p);
        auditoria.registrar(ENTIDADE, p.getId(), AcaoAuditoria.CRIACAO, null, r);
        return r;
    }

    @Transactional
    public PerguntaFormularioDTO atualizar(Long eventoId, Long id, PerguntaFormularioRequestDTO dto) {
        editavel(eventoId);
        PerguntaFormulario p = carregar(eventoId, id);
        PerguntaFormularioDTO antes = toDTO(p);
        preencher(p, dto, p.getOrdem());
        repository.saveAndFlush(p);
        PerguntaFormularioDTO depois = toDTO(p);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    /** Respostas ja dadas ficam guardadas na inscricao (com o texto da pergunta perdido, so o id). */
    @Transactional
    public void excluir(Long eventoId, Long id) {
        editavel(eventoId);
        PerguntaFormulario p = carregar(eventoId, id);
        PerguntaFormularioDTO antes = toDTO(p);
        repository.delete(p);
        repository.flush();
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    // ---------------------------- respostas ----------------------------

    /**
     * Valida as respostas contra as perguntas do evento e devolve o JSON normalizado ({id: resposta}).
     * Respostas a perguntas que nao existem sao descartadas.
     */
    public String validarRespostas(Long eventoId, Map<Long, Object> respostas) {
        Map<Long, Object> entrada = respostas == null ? Map.of() : respostas;
        Map<String, Object> saida = new LinkedHashMap<>();
        for (PerguntaFormulario p : repository.findByEventoIdOrderByOrdemAscIdAsc(eventoId)) {
            Object valor = normalizar(p, entrada.get(p.getId()));
            if (valor == null) {
                if (p.isObrigatoria()) {
                    throw new NegocioException("RESPOSTA_OBRIGATORIA", "Responda: " + p.getRotulo());
                }
                continue;
            }
            saida.put(String.valueOf(p.getId()), valor);
        }
        return saida.isEmpty() ? null : json.writeValueAsString(saida);
    }

    /** Respostas com o texto da pergunta, para o detalhe e a exportacao. */
    public List<InscricaoEventoDTO.Resposta> respostasLegiveis(Long eventoId, String respostasJson) {
        if (respostasJson == null) {
            return List.of();
        }
        Map<String, Object> mapa = json.readValue(respostasJson, new TypeReference<Map<String, Object>>() {
        });
        List<InscricaoEventoDTO.Resposta> lista = new ArrayList<>();
        for (PerguntaFormulario p : repository.findByEventoIdOrderByOrdemAscIdAsc(eventoId)) {
            Object v = mapa.get(String.valueOf(p.getId()));
            if (v != null) {
                lista.add(new InscricaoEventoDTO.Resposta(p.getId(), p.getRotulo(), texto(v)));
            }
        }
        return lista;
    }

    private Object normalizar(PerguntaFormulario p, Object v) {
        if (v == null || (v instanceof String s && s.isBlank())
                || (v instanceof Collection<?> c && c.isEmpty())) {
            return null;
        }
        List<String> opcoes = opcoes(p);
        String erro = "Resposta inválida para: " + p.getRotulo();
        return switch (p.getTipo()) {
            case TEXTO -> {
                String s = String.valueOf(v).trim();
                if (s.length() > MAX_RESPOSTA) {
                    throw new NegocioException("RESPOSTA_INVALIDA", "Resposta muito longa: " + p.getRotulo());
                }
                yield s;
            }
            case NUMERO -> {
                try {
                    yield new BigDecimal(String.valueOf(v).trim().replace(',', '.'));
                } catch (NumberFormatException e) {
                    throw new NegocioException("RESPOSTA_INVALIDA", erro);
                }
            }
            case SIM_NAO -> {
                if (v instanceof Boolean b) {
                    yield b;
                }
                String s = String.valueOf(v).trim().toLowerCase();
                if (s.equals("true") || s.equals("sim")) {
                    yield true;
                }
                if (s.equals("false") || s.equals("não") || s.equals("nao")) {
                    yield false;
                }
                throw new NegocioException("RESPOSTA_INVALIDA", erro);
            }
            case SELECAO -> {
                String s = String.valueOf(v).trim();
                if (!opcoes.contains(s)) {
                    throw new NegocioException("RESPOSTA_INVALIDA", erro);
                }
                yield s;
            }
            case MULTIPLA -> {
                List<String> lista = v instanceof Collection<?> c ? c.stream().map(String::valueOf).toList()
                        : List.of(String.valueOf(v));
                if (!opcoes.containsAll(lista)) {
                    throw new NegocioException("RESPOSTA_INVALIDA", erro);
                }
                yield lista.stream().distinct().toList();
            }
        };
    }

    private static String texto(Object v) {
        if (v instanceof Boolean b) {
            return b ? "Sim" : "Não";
        }
        if (v instanceof Collection<?> c) {
            return String.join(", ", c.stream().map(String::valueOf).toList());
        }
        return String.valueOf(v);
    }

    // ------------------------------------------------------------------

    private Evento editavel(Long eventoId) {
        Evento evento = eventoService.carregar(eventoId);
        acesso.exigirGestao(evento);
        if (evento.getStatus().isEncerrado()) {
            throw new NegocioException("EVENTO_ENCERRADO",
                    "O formulário de eventos finalizados ou cancelados não pode ser alterado.");
        }
        return evento;
    }

    private PerguntaFormulario carregar(Long eventoId, Long id) {
        return repository.findById(id).filter(p -> p.getEvento().getId().equals(eventoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pergunta", id));
    }

    private void preencher(PerguntaFormulario p, PerguntaFormularioRequestDTO dto, int ordemPadrao) {
        boolean comOpcoes = dto.tipo() == TipoPergunta.SELECAO || dto.tipo() == TipoPergunta.MULTIPLA;
        List<String> opcoes = dto.opcoes() == null ? List.of()
                : dto.opcoes().stream().filter(o -> o != null && !o.isBlank()).map(String::trim).distinct().toList();
        if (comOpcoes && opcoes.size() < 2) {
            throw new NegocioException("OPCOES_OBRIGATORIAS", "Informe ao menos duas opções.");
        }
        p.setRotulo(dto.rotulo().trim());
        p.setTipo(dto.tipo());
        p.setOpcoes(comOpcoes ? json.writeValueAsString(opcoes) : null);
        p.setObrigatoria(Boolean.TRUE.equals(dto.obrigatoria()));
        p.setOrdem(dto.ordem() == null ? ordemPadrao : dto.ordem());
    }

    private List<String> opcoes(PerguntaFormulario p) {
        return p.getOpcoes() == null ? List.of() : json.readValue(p.getOpcoes(), new TypeReference<List<String>>() {
        });
    }

    private PerguntaFormularioDTO toDTO(PerguntaFormulario p) {
        return new PerguntaFormularioDTO(p.getId(), p.getRotulo(), p.getTipo(), opcoes(p), p.isObrigatoria(),
                p.getOrdem());
    }
}
