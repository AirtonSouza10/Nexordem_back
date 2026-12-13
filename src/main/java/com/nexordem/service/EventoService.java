package com.nexordem.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.dominio.EventosDominio;
import com.nexordem.dto.EventoRequestDTO;
import com.nexordem.dto.EventoResponseDTO;
import com.nexordem.dto.EventoResumoDTO;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.EquipeEvento;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.LoteIngresso;
import com.nexordem.entidade.PerguntaFormulario;
import com.nexordem.entidade.RegraDesconto;
import com.nexordem.entidade.SessaoEvento;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.FuncaoEquipe;
import com.nexordem.enumerator.PapelEvento;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.enumerator.TipoEvento;
import com.nexordem.enumerator.TipoUpload;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.ComissaoRepository;
import com.nexordem.repository.EquipeEventoRepository;
import com.nexordem.repository.EventoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.PagamentoRepository;
import com.nexordem.repository.LoteIngressoRepository;
import com.nexordem.repository.PerguntaFormularioRepository;
import com.nexordem.repository.RegraDescontoRepository;
import com.nexordem.repository.SessaoEventoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.utils.HtmlSeguro;
import com.nexordem.utils.SlugUtils;

import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;

/** Cadastro do evento, mudancas de status e duplicacao. */
@Service
@RequiredArgsConstructor
public class EventoService {

    private static final String ENTIDADE = "Evento";

    private final EventoRepository eventoRepository;
    private final InscricaoEventoRepository inscricaoRepository;
    private final PagamentoRepository pagamentoRepository;
    private final SessaoEventoRepository sessaoRepository;
    private final LoteIngressoRepository loteRepository;
    private final RegraDescontoRepository regraRepository;
    private final PerguntaFormularioRepository perguntaRepository;
    private final ApplicationEventPublisher publicador;
    private final EquipeEventoRepository equipeRepository;
    private final UnidadeRepository unidadeRepository;
    private final ComissaoRepository comissaoRepository;
    private final EscopoUnidadeService escopo;
    private final EventoAcessoService acesso;
    private final AuditoriaService auditoria;
    private final ArquivoService arquivos;

    public record Filtro(String termo, Long unidadeId, Long comissaoId, StatusEvento status, TipoEvento tipo,
            LocalDateTime de, LocalDateTime ate) {
    }

    /** Eventos que o usuario pode ver: os das unidades do seu escopo e aqueles em que esta na equipe. */
    @Transactional(readOnly = true)
    public Page<EventoResumoDTO> listar(Filtro f, Pageable pageable) {
        Specification<Evento> spec = escopoDeVisao();
        if (f.termo() != null && !f.termo().isBlank()) {
            String t = "%" + f.termo().trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.like(cb.lower(root.get("titulo")), t));
        }
        if (f.unidadeId() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("unidade").get("id"), f.unidadeId()));
        }
        if (f.comissaoId() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("comissao").get("id"), f.comissaoId()));
        }
        if (f.status() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), f.status()));
        }
        if (f.tipo() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("tipo"), f.tipo()));
        }
        if (f.de() != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("dataFim"), f.de()));
        }
        if (f.ate() != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("dataInicio"), f.ate()));
        }
        Page<EventoResumoDTO> pagina = eventoRepository.findAll(spec, pageable).map(e -> toResumo(e, acesso.papel(e)));
        return comNumeros(pagina);
    }

    /** Vagas ocupadas e arrecadacao confirmada da pagina toda em duas consultas agrupadas. */
    private Page<EventoResumoDTO> comNumeros(Page<EventoResumoDTO> pagina) {
        List<Long> ids = pagina.getContent().stream().map(EventoResumoDTO::id).toList();
        if (ids.isEmpty()) {
            return pagina;
        }
        Map<Long, Long> ocupadas = new HashMap<>();
        for (Object[] l : inscricaoRepository.contarPorEventos(ids, StatusInscricao.OCUPAM_VAGA)) {
            ocupadas.put((Long) l[0], (Long) l[1]);
        }
        Map<Long, BigDecimal> recebido = new HashMap<>();
        for (Object[] l : pagamentoRepository.somarConfirmadosPorEventos(ids)) {
            recebido.put((Long) l[0], (BigDecimal) l[1]);
        }
        return pagina.map(r -> r.comNumeros(ocupadas.getOrDefault(r.id(), 0L),
                r.papel() == PapelEvento.CHECKIN ? null : recebido.getOrDefault(r.id(), BigDecimal.ZERO)));
    }

    @Transactional(readOnly = true)
    public EventoResponseDTO buscar(Long id) {
        Evento evento = carregar(id);
        PapelEvento papel = acesso.exigirCheckin(evento);
        return toResponse(evento, papel);
    }

    @Transactional
    public EventoResponseDTO criar(EventoRequestDTO dto) {
        if (escopo.usuarioLogado().getPerfil() != Perfil.SUPER_ADMIN
                && escopo.usuarioLogado().getPerfil() != Perfil.GESTOR) {
            throw new AcessoNegadoException("Apenas gestores criam eventos.");
        }
        Evento evento = new Evento();
        evento.setCriadoPor(escopo.usuarioLogado().getId());
        preencher(evento, dto);
        eventoRepository.save(evento);
        EventoResponseDTO resposta = toResponse(evento, PapelEvento.GESTAO);
        auditoria.registrar(ENTIDADE, evento.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public EventoResponseDTO atualizar(Long id, EventoRequestDTO dto) {
        Evento evento = carregar(id);
        acesso.exigirGestao(evento);
        if (evento.getStatus().isEncerrado()) {
            throw new NegocioException("EVENTO_ENCERRADO", "Eventos finalizados ou cancelados não podem ser alterados.");
        }
        EventoResponseDTO antes = toResponse(evento, PapelEvento.GESTAO);
        preencher(evento, dto);
        eventoRepository.saveAndFlush(evento);
        EventoResponseDTO depois = toResponse(evento, PapelEvento.GESTAO);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    /** Exclui um rascunho (com programacao e equipe). Eventos publicados devem ser cancelados. */
    @Transactional
    public void excluir(Long id) {
        Evento evento = carregar(id);
        acesso.exigirGestao(evento);
        if (evento.getStatus() != StatusEvento.RASCUNHO) {
            throw new NegocioException("EVENTO_NAO_RASCUNHO",
                    "Só é possível excluir eventos em rascunho. Para os demais, use Cancelar.");
        }
        EventoResponseDTO antes = toResponse(evento, PapelEvento.GESTAO);
        eventoRepository.delete(evento);
        eventoRepository.flush();
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    // ---------------------------- status ----------------------------

    public enum Acao {
        PUBLICAR, DESPUBLICAR, ENCERRAR_INSCRICOES, REABRIR_INSCRICOES, INICIAR, FINALIZAR
    }

    @Transactional
    public EventoResponseDTO mudarStatus(Long id, Acao acao) {
        Evento evento = carregar(id);
        acesso.exigirGestao(evento);
        StatusEvento atual = evento.getStatus();
        StatusEvento novo = switch (acao) {
            case PUBLICAR -> exigir(atual, StatusEvento.PUBLICADO, StatusEvento.RASCUNHO);
            case DESPUBLICAR -> exigir(atual, StatusEvento.RASCUNHO, StatusEvento.PUBLICADO,
                    StatusEvento.INSCRICOES_ENCERRADAS);
            case ENCERRAR_INSCRICOES -> exigir(atual, StatusEvento.INSCRICOES_ENCERRADAS, StatusEvento.PUBLICADO);
            case REABRIR_INSCRICOES -> exigir(atual, StatusEvento.PUBLICADO, StatusEvento.INSCRICOES_ENCERRADAS);
            case INICIAR -> exigir(atual, StatusEvento.EM_ANDAMENTO, StatusEvento.PUBLICADO,
                    StatusEvento.INSCRICOES_ENCERRADAS);
            case FINALIZAR -> exigir(atual, StatusEvento.FINALIZADO, StatusEvento.PUBLICADO,
                    StatusEvento.INSCRICOES_ENCERRADAS, StatusEvento.EM_ANDAMENTO);
        };
        if (novo == StatusEvento.PUBLICADO) {
            validarParaPublicar(evento);
        }
        EventoResponseDTO antes = toResponse(evento, PapelEvento.GESTAO);
        evento.setStatus(novo);
        eventoRepository.saveAndFlush(evento);
        if (novo == StatusEvento.FINALIZADO) {
            publicador.publishEvent(new EventosDominio.EventoFinalizado(id,
                    com.nexordem.security.UsuarioLogadoUtil.getUsuarioLogado().getId()));
        }
        EventoResponseDTO depois = toResponse(evento, PapelEvento.GESTAO);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public EventoResponseDTO cancelar(Long id, String motivo) {
        Evento evento = carregar(id);
        acesso.exigirGestao(evento);
        if (evento.getStatus().isEncerrado()) {
            throw new NegocioException("EVENTO_ENCERRADO", "O evento já está finalizado ou cancelado.");
        }
        EventoResponseDTO antes = toResponse(evento, PapelEvento.GESTAO);
        evento.setStatus(StatusEvento.CANCELADO);
        evento.setMotivoCancelamento(motivo.trim());
        eventoRepository.saveAndFlush(evento);
        publicador.publishEvent(new EventosDominio.EventoCancelado(id, motivo.trim()));
        EventoResponseDTO depois = toResponse(evento, PapelEvento.GESTAO);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.INATIVACAO, antes, depois);
        return depois;
    }

    private static StatusEvento exigir(StatusEvento atual, StatusEvento novo, StatusEvento... permitidos) {
        if (!Set.of(permitidos).contains(atual)) {
            throw new NegocioException("TRANSICAO_INVALIDA", "Esta ação não é possível com o evento " + nome(atual) + ".");
        }
        return novo;
    }

    private static String nome(StatusEvento s) {
        return switch (s) {
            case RASCUNHO -> "em rascunho";
            case PUBLICADO -> "publicado";
            case INSCRICOES_ENCERRADAS -> "com inscrições encerradas";
            case EM_ANDAMENTO -> "em andamento";
            case FINALIZADO -> "finalizado";
            case CANCELADO -> "cancelado";
        };
    }

    private void validarParaPublicar(Evento e) {
        if (!e.isGratuito() && (e.getValorBase() == null || e.getValorBase().signum() <= 0)) {
            throw new NegocioException("VALOR_OBRIGATORIO", "Informe o valor da inscrição antes de publicar.");
        }
        if (e.getDataFim().isBefore(LocalDateTime.now())) {
            throw new NegocioException("EVENTO_PASSADO", "Não é possível publicar um evento que já terminou.");
        }
    }

    // ---------------------------- duplicar ----------------------------

    /** Copia dados, programacao, equipe, lotes, descontos (usos zerados) e perguntas para um novo rascunho, sem inscricoes. */
    @Transactional
    public EventoResponseDTO duplicar(Long id) {
        Evento origem = carregar(id);
        acesso.exigirGestao(origem);

        Evento copia = new Evento();
        copia.setUnidade(origem.getUnidade());
        copia.setComissao(origem.getComissao());
        copia.setTitulo(limitar("Cópia de " + origem.getTitulo(), 200));
        copia.setSlug(slugDisponivel(SlugUtils.gerar(copia.getTitulo()), null));
        copia.setDescricao(origem.getDescricao());
        copia.setTipo(origem.getTipo());
        copia.setModalidade(origem.getModalidade());
        copia.setLocal(origem.getLocal());
        copia.setEndereco(origem.getEndereco());
        copia.setLinkTransmissao(origem.getLinkTransmissao());
        copia.setDataInicio(origem.getDataInicio());
        copia.setDataFim(origem.getDataFim());
        copia.setCargaHorariaTotal(origem.getCargaHorariaTotal());
        copia.setCargaHorariaManual(origem.isCargaHorariaManual());
        copia.setCapacidade(origem.getCapacidade());
        copia.setPermiteListaEspera(origem.isPermiteListaEspera());
        copia.setInscricoesAbertura(origem.getInscricoesAbertura());
        copia.setInscricoesEncerramento(origem.getInscricoesEncerramento());
        copia.setGratuito(origem.isGratuito());
        copia.setValorBase(origem.getValorBase());
        copia.setInstrucoesPagamento(origem.getInstrucoesPagamento());
        copia.setHorasLimiteCancelamento(origem.getHorasLimiteCancelamento());
        copia.setFrequenciaMinimaCertificado(origem.getFrequenciaMinimaCertificado());
        copia.setBanner(origem.getBanner());
        copia.setPublico(origem.isPublico());
        copia.setCriadoPor(escopo.usuarioLogado().getId());
        eventoRepository.save(copia);

        Map<Long, SessaoEvento> sessoes = new HashMap<>();
        for (SessaoEvento s : sessaoRepository.findByEventoIdOrderByOrdemAscInicioAscIdAsc(id)) {
            SessaoEvento n = new SessaoEvento();
            n.setEvento(copia);
            n.setTitulo(s.getTitulo());
            n.setDescricao(s.getDescricao());
            n.setInicio(s.getInicio());
            n.setFim(s.getFim());
            n.setLocal(s.getLocal());
            n.setCargaHoraria(s.getCargaHoraria());
            n.setOrdem(s.getOrdem());
            sessoes.put(s.getId(), sessaoRepository.save(n));
        }
        for (EquipeEvento m : equipeRepository.listarDoEvento(id)) {
            EquipeEvento n = new EquipeEvento();
            n.setEvento(copia);
            n.setPessoa(m.getPessoa());
            n.setSessao(m.getSessao() == null ? null : sessoes.get(m.getSessao().getId()));
            n.setFuncao(m.getFuncao());
            n.setFuncaoDescricao(m.getFuncaoDescricao());
            n.setMiniCurriculo(m.getMiniCurriculo());
            n.setFoto(m.getFoto());
            n.setExibirNaPaginaPublica(m.isExibirNaPaginaPublica());
            n.setUsuario(m.getUsuario());
            n.setOrdem(m.getOrdem());
            equipeRepository.save(n);
        }
        for (LoteIngresso l : loteRepository.findByEventoIdOrderByOrdemAscInicioVigenciaAscIdAsc(id)) {
            LoteIngresso n = new LoteIngresso();
            n.setEvento(copia);
            n.setNome(l.getNome());
            n.setValor(l.getValor());
            n.setInicioVigencia(l.getInicioVigencia());
            n.setFimVigencia(l.getFimVigencia());
            n.setQuantidadeMaxima(l.getQuantidadeMaxima());
            n.setOrdem(l.getOrdem());
            loteRepository.save(n);
        }
        for (RegraDesconto r : regraRepository.listarDoEvento(id)) {
            regraRepository.save(RegraDescontoService.copiar(r, copia));
        }
        for (PerguntaFormulario p : perguntaRepository.findByEventoIdOrderByOrdemAscIdAsc(id)) {
            PerguntaFormulario n = new PerguntaFormulario();
            n.setEvento(copia);
            n.setRotulo(p.getRotulo());
            n.setTipo(p.getTipo());
            n.setOpcoes(p.getOpcoes());
            n.setObrigatoria(p.isObrigatoria());
            n.setOrdem(p.getOrdem());
            perguntaRepository.save(n);
        }
        EventoResponseDTO resposta = toResponse(copia, PapelEvento.GESTAO);
        auditoria.registrar(ENTIDADE, copia.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    // ---------------------------- banner ----------------------------

    @Transactional
    public EventoResponseDTO enviarBanner(Long id, MultipartFile arquivo) {
        Evento evento = carregar(id);
        acesso.exigirGestao(evento);
        evento.setBanner(arquivos.receber(arquivo, TipoUpload.IMAGEM, true));
        eventoRepository.saveAndFlush(evento);
        return toResponse(evento, PapelEvento.GESTAO);
    }

    @Transactional
    public EventoResponseDTO removerBanner(Long id) {
        Evento evento = carregar(id);
        acesso.exigirGestao(evento);
        evento.setBanner(null);
        eventoRepository.saveAndFlush(evento);
        return toResponse(evento, PapelEvento.GESTAO);
    }

    /** Soma das sessoes, quando a carga horaria nao foi informada manualmente. */
    @Transactional
    public void recalcularCargaHoraria(Evento evento) {
        if (!evento.isCargaHorariaManual()) {
            evento.setCargaHorariaTotal((int) sessaoRepository.somarCargaHoraria(evento.getId()));
        }
    }

    // ------------------------------------------------------------------

    public Evento carregar(Long id) {
        return eventoRepository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Evento", id));
    }

    private Specification<Evento> escopoDeVisao() {
        Usuario u = escopo.usuarioLogado();
        Long empresaId = escopo.empresaId();
        if (empresaId == null) {
            return (root, query, cb) -> cb.disjunction();
        }
        // administrador da empresa: todas as unidades da empresa; gestor: as do seu escopo
        Set<Long> unidades = u.getPerfil() == Perfil.SUPER_ADMIN || u.getPerfil() == Perfil.GESTOR
                ? escopo.idsPermitidos()
                : Set.of();
        Long usuarioId = u.getId();
        Specification<Evento> daEmpresa = (root, query, cb) -> cb.equal(root.get("unidade").get("empresa").get("id"),
                empresaId);
        return daEmpresa.and((root, query, cb) -> {
            Subquery<Long> sq = query.subquery(Long.class);
            Root<EquipeEvento> eq = sq.from(EquipeEvento.class);
            sq.select(eq.get("id")).where(cb.equal(eq.get("evento"), root),
                    cb.equal(eq.get("usuario").get("id"), usuarioId),
                    eq.get("funcao").in(FuncaoEquipe.ORGANIZADOR, FuncaoEquipe.CHECKIN));
            var naEquipe = cb.exists(sq);
            return unidades.isEmpty() ? naEquipe : cb.or(root.get("unidade").get("id").in(unidades), naEquipe);
        });
    }

    private void preencher(Evento evento, EventoRequestDTO dto) {
        escopo.verificarAcesso(dto.unidadeId());
        Unidade unidade = unidadeRepository.findById(dto.unidadeId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", dto.unidadeId()));
        if (!unidade.isAtivo() && (evento.getUnidade() == null || !evento.getUnidade().getId().equals(unidade.getId()))) {
            throw new NegocioException("UNIDADE_INATIVA", "A unidade está inativa.");
        }
        Comissao comissao = null;
        if (dto.comissaoId() != null) {
            comissao = comissaoRepository.findById(dto.comissaoId())
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Comissão", dto.comissaoId()));
            if (!comissao.getUnidade().getId().equals(unidade.getId())) {
                throw new NegocioException("COMISSAO_OUTRA_UNIDADE", "A comissão não pertence à unidade do evento.");
            }
        }
        if (dto.dataFim().isBefore(dto.dataInicio())) {
            throw new NegocioException("DATAS_INVALIDAS", "O término deve ser depois do início.");
        }
        if (dto.inscricoesAbertura() != null && dto.inscricoesEncerramento() != null
                && dto.inscricoesEncerramento().isBefore(dto.inscricoesAbertura())) {
            throw new NegocioException("DATAS_INSCRICAO_INVALIDAS",
                    "O encerramento das inscrições deve ser depois da abertura.");
        }
        boolean gratuito = !Boolean.FALSE.equals(dto.gratuito());
        BigDecimal valor = gratuito ? null : dto.valorBase();
        if (!gratuito && (valor == null || valor.signum() <= 0)) {
            throw new NegocioException("VALOR_OBRIGATORIO", "Informe o valor da inscrição do evento pago.");
        }
        boolean manual = Boolean.TRUE.equals(dto.cargaHorariaManual());
        if (manual && dto.cargaHorariaTotal() == null) {
            throw new NegocioException("CARGA_HORARIA_OBRIGATORIA", "Informe a carga horária total.");
        }

        evento.setUnidade(unidade);
        evento.setComissao(comissao);
        evento.setTitulo(dto.titulo().trim().replaceAll("\\s+", " "));
        String slug = vazio(dto.slug()) ? null : dto.slug().trim();
        if (slug == null) {
            evento.setSlug(evento.getSlug() != null ? evento.getSlug()
                    : slugDisponivel(SlugUtils.gerar(evento.getTitulo()), evento.getId()));
        } else {
            boolean usado = evento.getId() == null ? eventoRepository.existsBySlug(slug)
                    : eventoRepository.existsBySlugAndIdNot(slug, evento.getId());
            if (usado) {
                throw new NegocioException("SLUG_DUPLICADO", "Este endereço já é usado por outro evento.");
            }
            evento.setSlug(slug);
        }
        evento.setDescricao(HtmlSeguro.limpar(dto.descricao()));
        evento.setTipo(dto.tipo());
        evento.setModalidade(dto.modalidade());
        evento.setLocal(texto(dto.local()));
        evento.setEndereco(texto(dto.endereco()));
        evento.setLinkTransmissao(texto(dto.linkTransmissao()));
        evento.setDataInicio(dto.dataInicio());
        evento.setDataFim(dto.dataFim());
        evento.setCargaHorariaManual(manual);
        if (manual) {
            evento.setCargaHorariaTotal(dto.cargaHorariaTotal());
        } else if (evento.getId() != null) {
            recalcularCargaHoraria(evento);
        }
        evento.setCapacidade(dto.capacidade());
        evento.setPermiteListaEspera(dto.capacidade() != null && Boolean.TRUE.equals(dto.permiteListaEspera()));
        evento.setInscricoesAbertura(dto.inscricoesAbertura());
        evento.setInscricoesEncerramento(dto.inscricoesEncerramento());
        evento.setGratuito(gratuito);
        evento.setValorBase(valor);
        evento.setInstrucoesPagamento(gratuito ? null : texto(dto.instrucoesPagamento()));
        evento.setHorasLimiteCancelamento(Optional.ofNullable(dto.horasLimiteCancelamento()).orElse(24));
        evento.setFrequenciaMinimaCertificado(Optional.ofNullable(dto.frequenciaMinimaCertificado()).orElse(75));
        evento.setPublico(!Boolean.FALSE.equals(dto.publico()));
    }

    private String slugDisponivel(String base, Long id) {
        String slug = base;
        for (int n = 2; id == null ? eventoRepository.existsBySlug(slug) : eventoRepository.existsBySlugAndIdNot(slug, id); n++) {
            slug = base + "-" + n;
        }
        return slug;
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }

    private static String texto(String s) {
        return vazio(s) ? null : s.trim();
    }

    private static String limitar(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    public EventoResumoDTO toResumo(Evento e, PapelEvento papel) {
        return new EventoResumoDTO(e.getId(), e.getTitulo(), e.getSlug(), e.getTipo(), e.getModalidade(),
                e.getStatus(), e.getDataInicio(), e.getDataFim(), e.getLocal(), e.getUnidade().getId(),
                e.getUnidade().getNome(), e.getComissao() == null ? null : e.getComissao().getId(),
                e.getComissao() == null ? null : e.getComissao().getNome(), e.getCapacidade(), e.isGratuito(),
                e.getValorBase(), e.isPublico(), ArquivoService.urlPublica(e.getBanner()), e.getCargaHorariaTotal(),
                papel, null, null);
    }

    public EventoResponseDTO toResponse(Evento e, PapelEvento papel) {
        long sessoes = e.getId() == null ? 0 : sessaoRepository.countByEventoId(e.getId());
        long equipe = e.getId() == null ? 0 : equipeRepository.countByEventoId(e.getId());
        return new EventoResponseDTO(e.getId(), e.getUnidade().getId(), e.getUnidade().getNome(),
                e.getComissao() == null ? null : e.getComissao().getId(),
                e.getComissao() == null ? null : e.getComissao().getNome(), e.getTitulo(), e.getSlug(),
                e.getDescricao(), e.getTipo(), e.getModalidade(), e.getLocal(), e.getEndereco(),
                e.getLinkTransmissao(), e.getDataInicio(), e.getDataFim(), e.getCargaHorariaTotal(),
                e.isCargaHorariaManual(), e.getCapacidade(), e.isPermiteListaEspera(), e.getInscricoesAbertura(),
                e.getInscricoesEncerramento(), e.isGratuito(), e.getValorBase(), e.getInstrucoesPagamento(),
                e.getHorasLimiteCancelamento(), e.getFrequenciaMinimaCertificado(), e.getStatus(),
                e.getMotivoCancelamento(), ArquivoService.urlPublica(e.getBanner()), e.isPublico(), sessoes, equipe,
                e.getCriadoEm(), e.getAtualizadoEm(), papel);
    }
}
